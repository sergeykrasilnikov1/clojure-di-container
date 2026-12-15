# API ядра

Сгенерировано из docstring функций `di.core`.

## build-container

```clojure
build-container [config]
```

Создаёт контейнер из map: ключ -> {:factory (fn [resolve] ...),
  :scope :singleton/:prototype, :init (fn [object] ...), :destroy (fn [object] ...)}.
  По умолчанию используется singleton. Объекты создаются при первом запросе.

## close-container

```clojure
close-container [{:keys [state]}]
```

Закрывает контейнер. Вызывает destroy для всех созданных объектов,
  включая prototype, в обратном порядке создания. Повторное закрытие безопасно.
  При ошибках destroy остальные объекты всё равно завершаются.

## resolve-instance

```clojure
resolve-instance [container key]
```

Получает объект по Protocol, Java-интерфейсу или обычному ключу.
  Singleton создаётся один раз, prototype — при каждом запросе.
  Фабрика использует переданную функцию resolve только во время создания.
