(ns cycleplay
  #?(:cljs (:require-macros [cycleplay :refer [play!]])))

;; Load https://vlazzarini.github.io/litePlay.js/litePlay.constants.js
;; and call js/lpRun from a click handler before playing.
#?(:clj
   (defmacro play! [& lines]
     (when-not (and (seq lines)
                    (every? #(and (list? %) (symbol? (first %)) (next %)) lines))
       (throw (IllegalArgumentException. "Expected (play! (instrument step ... ) ...)")))
     `(queue! '~lines)))

#?(:cljs
   (do
     (defonce ^:private transport
       (atom {:bpm 120 :timer nil :lines nil}))

     (defn bpm! [tempo]
       (when-not (and (number? tempo) (js/isFinite tempo) (pos? tempo))
         (throw (js/Error. "Expected a positive tempo")))
       (swap! transport assoc :bpm tempo)
       tempo)

     (defn stop! []
       (js/clearTimeout (:timer @transport))
       (swap! transport assoc :timer nil :lines nil)
       (.stop js/lp))

     (defn- pitch [step]
       (or (when (and (integer? step) (<= 0 step 127)) step)
           ('{kick 35 snare 40 hat 42 clap 39} step)
           (when-let [[_ note accidental octave]
                      (re-matches #"([a-g])([sb]?)([0-9])" (str step))]
             (let [n (+ (* 12 (inc (js/parseInt octave 10)))
                        ({"c" 0 "d" 2 "e" 4 "f" 5 "g" 7 "a" 9 "b" 11} note)
                        ({"s" 1 "b" -1 "" 0} accidental))]
               (when (<= 0 n 127) n)))
           (throw (js/Error. (str "Unknown step " step)))))

     ;; Compile each step to a function of the bar number, offset and length.
     (defn- pattern [step]
       (cond
         (= '_ step) (constantly [])
         (and (coll? step) (empty? step))
         (throw (js/Error. "Empty pattern"))

         (vector? step)
         (let [parts (mapv pattern step)]
           (fn [bar start length]
             (let [width (/ length (count parts))]
               (mapcat (fn [i] ((parts i) bar (+ start (* i width)) width))
                       (range (count parts))))))

         (set? step)
         (let [voices (mapv pattern step)]
           (fn [bar start length]
             (mapcat #(% bar start length) voices)))

         (and (seq? step) (= 'alt (first step)) (next step))
         (let [choices (mapv pattern (rest step))]
           (fn [bar start length]
             ((choices (mod bar (count choices))) bar start length)))

         (and (seq? step) (= '* (first step)) (= 3 (count step))
              (pos-int? (second step)))
         (pattern (vec (repeat (second step) (last step))))

         :else
         (let [note (pitch step)]
           (fn [_ start length] [[note 0.5 start length]]))))

     (defn- line [[instrument & steps]]
       (let [voice (aget js/lp (name instrument))
             events (pattern (vec steps))]
         (when-not voice
           (throw (js/Error. (str "Unknown instrument " instrument))))
         (fn [bar length]
           (map #(to-array (conj % voice)) (events bar 0 length)))))

     (defn- tick! [bar deadline]
       (let [{:keys [lines bpm]} @transport
             length (/ 240 bpm)
             end (+ deadline (* 1000 length))
             events (mapcat #(% bar length) lines)]
         (when (seq events)
           (.apply (.-play js/lp) js/lp (to-array events)))
         (swap! transport assoc :timer
                (js/setTimeout #(tick! (inc bar) end)
                               (max 0 (- end (.now js/performance)))))))

     (defn ^:no-doc queue! [score]
       (let [lines (mapv line score)]
         (swap! transport assoc :lines lines)
         (when (nil? (:timer @transport))
           (tick! 0 (.now js/performance))))
       nil)))

(comment
  (bpm! 120)
  (play! (drums kick _ snare _)
         (drums (* 8 hat))
         (piano c4 [e4 g4] _ (alt a4 b4))
         (bass c2 _ g2 _))
  (stop!))
