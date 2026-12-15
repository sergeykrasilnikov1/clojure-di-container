(ns di.test-runner
  (:require [clojure.test :as test]
            [di.core-test]))

(defn -main [& _]
  (let [{:keys [fail error]} (test/run-tests 'di.core-test)]
    (System/exit (if (zero? (+ fail error)) 0 1))))
