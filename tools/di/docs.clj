(ns di.docs
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [di.core]))

(defn -main [& _]
  (io/make-parents "docs/API.md")
  (spit "docs/API.md"
        (str "# API ядра\n\nСгенерировано из docstring функций `di.core`.\n\n"
             (str/join "\n"
                       (for [[name function] (sort-by key (ns-publics 'di.core))
                             :let [{:keys [arglists doc]} (meta function)]]
                         (str "## " name "\n\n```clojure\n" name " "
                              (first arglists) "\n```\n\n" doc "\n")))))
  (println "Создан docs/API.md"))
