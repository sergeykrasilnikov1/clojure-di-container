(ns di.core-test
  (:require [clojure.test :refer [deftest is]]
            [di.core :as di]))

(defprotocol Message
  (message [this]))

(defrecord Text [value]
  Message
  (message [_] value))

(defrecord Service [text])

(deftest protocol-and-record-injection
  (let [container (di/build-container
                   {Message {:factory (fn [_] (->Text "hello"))}
                    :service {:factory (fn [resolve] (->Service (resolve Message)))}})]
    (try
      (is (= "hello" (message (:text (di/resolve-instance container :service)))))
      (is (identical? (di/resolve-instance container Message)
                      (:text (di/resolve-instance container :service))))
      (finally (di/close-container container)))))

(deftest scopes-and-lazy-creation
  (let [calls (atom 0)
        factory (fn [_] (swap! calls inc) (Object.))
        container (di/build-container {:single {:factory factory}
                                       :proto {:factory factory :scope :prototype}})]
    (try
      (is (zero? @calls))
      (is (identical? (di/resolve-instance container :single)
                      (di/resolve-instance container :single)))
      (is (not (identical? (di/resolve-instance container :proto)
                           (di/resolve-instance container :proto))))
      (is (= 3 @calls))
      (finally (di/close-container container)))))

(deftest lifecycle-order-and-prototypes
  (let [events (atom [])
        container (di/build-container
                   {:dep {:factory (fn [_] :dependency)
                          :init #(swap! events conj [:init %])
                          :destroy #(swap! events conj [:destroy %])}
                    :app {:scope :prototype
                          :factory (fn [resolve] (resolve :dep) :application)
                          :init #(swap! events conj [:init %])
                          :destroy #(swap! events conj [:destroy %])}})]
    (di/resolve-instance container :app)
    (di/resolve-instance container :app)
    (di/close-container container)
    (di/close-container container)
    (is (= [[:init :dependency] [:init :application] [:init :application]
            [:destroy :application] [:destroy :application] [:destroy :dependency]]
           @events))
    (is (thrown-with-msg? clojure.lang.ExceptionInfo #"закрыт"
                          (di/resolve-instance container :app)))))

(deftest invalid-configurations
  (doseq [config [nil {:x {}} {:x {:factory identity :scope :other}}
                  {:x {:factory identity :init 1}}
                  {:x {:factory identity :destroy 1}}]]
    (is (thrown? clojure.lang.ExceptionInfo (di/build-container config)))))

(deftest missing-and-cyclic-dependencies
  (let [container (di/build-container
                   {:a {:factory (fn [resolve] (resolve :b))}
                    :b {:factory (fn [resolve] (resolve :a))}})]
    (try
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"не зарегистрирована"
                            (di/resolve-instance container :missing)))
      (try
        (di/resolve-instance container :a)
        (is false "Ожидалась ошибка цикла")
        (catch clojure.lang.ExceptionInfo error
          (is (= [:a :b :a] (:path (ex-data error))))))
      (finally (di/close-container container)))))

(deftest registered-types-are-checked
  (doseq [key [Message Runnable]]
    (let [container (di/build-container {key {:factory (fn [_] (Object.))}})]
      (try
        (is (thrown-with-msg? clojure.lang.ExceptionInfo #"не реализует"
                              (di/resolve-instance container key)))
        (finally (di/close-container container))))))

(deftest java-factory-contract
  (let [container (di/build-container
                   {Runnable {:factory (fn [_] (reify Runnable (run [_])))}})]
    (try
      (is (instance? Runnable (di/resolve-instance container Runnable)))
      (finally (di/close-container container)))))

(deftest failed-initialization-is-not-cached
  (let [calls (atom 0)
        container (di/build-container
                   {:x {:factory (fn [_] (Object.))
                        :init (fn [_]
                                (when (= 1 (swap! calls inc))
                                  (throw (ex-info "init failed" {}))))}})]
    (try
      (is (thrown? clojure.lang.ExceptionInfo (di/resolve-instance container :x)))
      (is (some? (di/resolve-instance container :x)))
      (is (= 2 @calls))
      (finally (di/close-container container)))))

(deftest shutdown-continues-after-error
  (let [events (atom [])
        container (di/build-container
                   {:a {:factory (fn [_] :a) :destroy #(swap! events conj %)}
                    :b {:factory (fn [_] :b)
                        :destroy (fn [_] (throw (ex-info "destroy failed" {})))}})]
    (di/resolve-instance container :a)
    (di/resolve-instance container :b)
    (is (thrown? clojure.lang.ExceptionInfo (di/close-container container)))
    (is (= [:a] @events))
    (is (nil? (di/close-container container)))))
