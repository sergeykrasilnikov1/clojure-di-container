(ns di.example
  (:require [di.core :as di]))

(defprotocol Greeting
  (greet [this name]))

(defrecord Greeter [prefix]
  Greeting
  (greet [_ name] (str prefix ", " name "!")))

(defrecord Application [greeter])

(defn -main [& _]
  (let [container
        (di/build-container
         {Greeting {:factory (fn [_] (->Greeter "Привет"))
                    :init (fn [_] (println "Greeter создан"))
                    :destroy (fn [_] (println "Greeter завершён"))}
          :app {:scope :prototype
                :factory (fn [resolve] (->Application (resolve Greeting)))}})]
    (try
      (let [app (di/resolve-instance container :app)]
        (println (greet (:greeter app) "Сергей"))
        (println "Один Greeter:"
                 (identical? (:greeter app) (di/resolve-instance container Greeting)))
        (println "Новый Application:"
                 (not (identical? app (di/resolve-instance container :app)))))
      (finally (di/close-container container)))))
