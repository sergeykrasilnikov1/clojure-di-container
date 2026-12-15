(ns di.core)

(defn build-container
  "Создаёт контейнер из map: ключ -> {:factory (fn [resolve] ...),
  :scope :singleton/:prototype, :init (fn [object] ...), :destroy (fn [object] ...)}.
  По умолчанию используется singleton. Объекты создаются при первом запросе."
  [config]
  (when-not (map? config)
    (throw (ex-info "Конфигурация должна быть map" {})))
  (doseq [[key {:keys [factory scope init destroy] :or {scope :singleton}}] config]
    (when-not (and (fn? factory) (#{:singleton :prototype} scope)
                   (or (nil? init) (fn? init))
                   (or (nil? destroy) (fn? destroy)))
      (throw (ex-info "Неверная регистрация" {:key key}))))
  {:config config
   :state (atom {:instances {} :created [] :closed? false})})

(defn- check-type [key object]
  ;; Protocol — это map. Java-интерфейс — объект Class.
  (let [valid? (cond
                 (and (map? key) (:on-interface key)) (satisfies? key object)
                 (class? key) (instance? key object)
                 :else true)]
    (when-not valid?
      (throw (ex-info "Объект не реализует указанный тип" {:key key})))))

(defn- resolve-object [{:keys [config state] :as container} key path]
  (when (:closed? @state)
    (throw (ex-info "Контейнер закрыт" {})))
  (when (some #(= key %) path)
    (throw (ex-info "Циклическая зависимость" {:path (conj path key)})))
  (if-let [entry (find (:instances @state) key)]
    (val entry)
    (let [{:keys [factory scope init destroy] :or {scope :singleton}}
          (or (get config key)
              (throw (ex-info "Зависимость не зарегистрирована" {:key key})))
          object (factory #(resolve-object container % (conj path key)))]
      (check-type key object)
      (when init (init object))
      (swap! state update :created conj [object destroy])
      (when (= scope :singleton)
        (swap! state assoc-in [:instances key] object))
      object)))

(defn resolve-instance
  "Получает объект по Protocol, Java-интерфейсу или обычному ключу.
  Singleton создаётся один раз, prototype — при каждом запросе.
  Фабрика использует переданную функцию resolve только во время создания."
  [container key]
  ;; Один замок не даёт двум потокам одновременно создать один singleton.
  (locking (:state container)
    (resolve-object container key [])))

(defn close-container
  "Закрывает контейнер. Вызывает destroy для всех созданных объектов,
  включая prototype, в обратном порядке создания. Повторное закрытие безопасно.
  При ошибках destroy остальные объекты всё равно завершаются."
  [{:keys [state]}]
  (locking state
    (let [created (:created @state)]
      (reset! state {:instances {} :created [] :closed? true})
      (let [errors (atom [])]
        (doseq [[object destroy] (reverse created)]
          (when destroy
            (try (destroy object)
                 (catch Exception error (swap! errors conj error)))))
        (when (seq @errors)
          (throw (ex-info "Ошибка завершения объектов" {:errors @errors})))))))
