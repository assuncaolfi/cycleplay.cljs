(require '[cycleplay :refer [play! bpm! stop!]])

(let [button (.createElement js/document "button")
      script (.createElement js/document "script")]
  (.prepend (.-body js/document) button)
  (set! (.-disabled button) true)
  (set! (.-textContent button) "Loading litePlay…")
  (set! (.-onerror script)
        #(set! (.-textContent button) "Could not load litePlay. Check your connection."))
  (set! (.-onload script)
        (fn []
          (set! (.-textContent button) "Start audio")
          (set! (.-disabled button) false)))
  (set! (.-onclick button)
        (fn []
          (set! (.-disabled button) true)
          (set! (.-textContent button) "Starting audio…")
          (js/lpRun #(set! (.-textContent button) "Audio ready"))))
  (set! (.-src script) "https://vlazzarini.github.io/litePlay.js/litePlay.constants.js")
  (.appendChild (.-head js/document) script))
