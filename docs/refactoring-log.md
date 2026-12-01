# Refactoring Log

Each entry records one refactoring: the code smell, the code before, the code after, and the commit that made the change.

## SCRUM-30: Move duplicate-ticker lookup into StockRepository

**Smell:** Feature Envy. `UniqueTickerRule` reached into the stock list itself (`findAll()`) and
compared tickers, which is data-access work that belongs to the repository.

**Refactoring:** Move Method. Added `StockRepository.existsByTicker(ticker, excludingId)`, implemented
by `InMemoryStockRepository` and the test double `FakeStockRepository`. `UniqueTickerRule` now asks
the repository and no longer calls `findAll()`.

**Before** (`UniqueTickerRule.validate`):

```java
boolean taken = stockRepository.findAll().stream()
        .filter(existing -> idBeingUpdated == null || existing.getId() != idBeingUpdated)
        .anyMatch(existing -> existing.getTicker().equalsIgnoreCase(stock.ticker()));
```

**After** (`UniqueTickerRule.validate`):

```java
boolean taken = stockRepository.existsByTicker(stock.ticker(), idBeingUpdated);
```

**After** (`InMemoryStockRepository`):

```java
@Override
public boolean existsByTicker(String ticker, Integer excludingId) {
    return stocks.values().stream()
            .filter(stock -> excludingId == null || stock.getId() != excludingId)
            .anyMatch(stock -> stock.getTicker().equalsIgnoreCase(ticker));
}
```

**Tests:** `InMemoryStockRepositoryTest` covers case-insensitive matches, free tickers, and the excluded
stock. `UniqueTickerRuleTest` is unchanged and still passes. The full backend suite is green (60 tests).

**Commit:** [5fde43c](https://github.com/justinsaphier/alpha-draft/commit/5fde43c) — SCRUM-30: Move duplicate-ticker lookup into StockRepository

## SCRUM-31: Move stock id generation into StockRepository

**Smell:** Feature Envy. `StockService` scanned the whole repository (`findAll()`) and kept its own
`lastIssuedId` to pick the next id. Id allocation is storage knowledge, so it belongs with the repository.

**Refactoring:** Move Method. Added `StockRepository.nextId()`. `InMemoryStockRepository` keeps a
high-water mark: `save()` raises it and `nextId()` increments it. Deleting a stock never lowers it, so
an id is never reused.

**Before** (`StockService`):

```java
private int lastIssuedId;

private int nextId() {
    int highestStored = stockRepository.findAll().stream().mapToInt(Stock::getId).max().orElse(0);
    lastIssuedId = Math.max(lastIssuedId, highestStored) + 1;
    return lastIssuedId;
}

// in createStock
return stockRepository.save(new Stock(nextId(), stock.ticker(), stock.name(), stock.sector()));
```

**After** (`StockService`):

```java
// in createStock
return stockRepository.save(new Stock(stockRepository.nextId(), stock.ticker(), stock.name(), stock.sector()));
```

**After** (`InMemoryStockRepository`):

```java
private final AtomicInteger highestId = new AtomicInteger();

@Override
public Stock save(Stock stock) {
    stocks.put(stock.getId(), stock);
    highestId.accumulateAndGet(stock.getId(), Math::max);
    return stock;
}

@Override
public int nextId() {
    return highestId.incrementAndGet();
}
```

**Tests:** `InMemoryStockRepositoryTest` covers the first id, ids after the highest saved id, and ids
that are not reused after a delete. `StockServiceTest.createStockDoesNotReuseTheIdOfADeletedStock` still
passes against the fake. The full backend suite is green (60 tests).

**Commit:** [7336381](https://github.com/justinsaphier/alpha-draft/commit/7336381) — SCRUM-31: Move stock id generation into StockRepository

## SCRUM-32: Extract shared blank-field check from validation rules

**Smell:** Duplicated Code. The "null or blank" check was written in `RequiredFieldsRule` (as a private
helper), `AllowedSectorRule` and `UniqueTickerRule` (inline). `StockRequest.normalized()` repeated the
same null handling (`x == null ? null : x.trim()`) for each field.

**Refactoring:** Extract Method. Added `FieldChecks.isBlank(String)` in the validation package. All three
rules call it, and `StockRequest.normalized()` now uses a `trimmed(String)` helper.

**Before** (`AllowedSectorRule.validate`):

```java
if (stock.sector() == null || stock.sector().isBlank() || SECTORS.contains(stock.sector())) {
    return Map.of();
}
```

**Before** (`StockRequest.normalized`):

```java
return new StockRequest(
        ticker == null ? null : ticker.trim().toUpperCase(),
        name == null ? null : name.trim(),
        sector == null ? null : sector.trim());
```

**After** (`AllowedSectorRule.validate`):

```java
if (FieldChecks.isBlank(stock.sector()) || SECTORS.contains(stock.sector())) {
    return Map.of();
}
```

**After** (`FieldChecks`):

```java
public static boolean isBlank(String value) {
    return value == null || value.isBlank();
}
```

**After** (`StockRequest.normalized`):

```java
String cleanTicker = trimmed(ticker);
return new StockRequest(
        cleanTicker == null ? null : cleanTicker.toUpperCase(),
        trimmed(name),
        trimmed(sector));
```

**Tests:** `FieldChecksTest` covers null, empty, whitespace and text. `StockRequestTest` covers trimming,
uppercasing the ticker, and keeping missing fields null. The existing rule tests are unchanged and still
pass. The full backend suite is green (63 tests).

**Commit:** [964e4d9](https://github.com/justinsaphier/alpha-draft/commit/964e4d9) — SCRUM-32: Extract shared blank-field check from validation rules

## SCRUM-33: Move 400 error handling into a @RestControllerAdvice

**Smell:** Divergent Change. `StockController` changed for two unrelated reasons: when the endpoints
changed, and when the way validation errors are reported changed. Its two `@ExceptionHandler` methods
and the error-body helper sat beside the endpoints.

**Refactoring:** Extract Class. Moved the handlers into `StockErrorHandler`, a `@RestControllerAdvice`
scoped with `assignableTypes = StockController.class`. `StockController` now holds only its endpoints,
under one class-level `@RequestMapping("/stocks")`.

**Before** (`StockController`, excerpt):

```java
@RestController
public class StockController {

    @GetMapping("/stocks")
    public List<Stock> getStocks() { ... }

    @PostMapping("/stocks")
    public ResponseEntity<Stock> createStock(...) { ... }

    @ExceptionHandler(StockValidationException.class)
    public ResponseEntity<Map<String, Map<String, String>>> handleValidation(StockValidationException e) {
        return errors(e.getErrors());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Map<String, String>>> handleUnreadableBody(HttpMessageNotReadableException e) {
        return errors(Map.of("body", "Request body must be a JSON stock with ticker, name and sector."));
    }
    ...
}
```

**After** (`StockController`, excerpt):

```java
@RestController
@RequestMapping("/stocks")
public class StockController {

    @GetMapping
    public List<Stock> getStocks() { ... }

    @PostMapping
    public ResponseEntity<Stock> createStock(...) { ... }
    ...
}
```

**After** (`StockErrorHandler`):

```java
@RestControllerAdvice(assignableTypes = StockController.class)
public class StockErrorHandler {

    @ExceptionHandler(StockValidationException.class)
    public ResponseEntity<Map<String, Map<String, String>>> handleValidation(StockValidationException e) {
        return errors(e.getErrors());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Map<String, String>>> handleUnreadableBody(HttpMessageNotReadableException e) {
        return errors(Map.of("body", "Request body must be a JSON stock with ticker, name and sector."));
    }
    ...
}
```

**Tests:** `StockControllerTest` is unchanged and passes. Its 400 cases (validation errors, malformed or
missing JSON body) run through the advice, because `@WebMvcTest` loads `@ControllerAdvice` beans. The full
backend suite is green (57 tests).

**Commit:** [3703aeb](https://github.com/justinsaphier/alpha-draft/commit/3703aeb) — SCRUM-33: Move 400 error handling into a @RestControllerAdvice


## SCRUM-34: Extract shared error handling in useStocks into runAction

**Smell:** Duplicated Code. `addStock`, `editStock` and `removeStock` in the `useStocks` hook each repeated
the same steps: clear the last error, try the call, and on failure record "Could not ...: reason". Only the
call and the message differed.

**Refactoring:** Extract Method (Extract Function). Added `runAction(action, failurePrefix, { rethrow })`,
which holds the shared steps. Each of the three functions now passes only its call and its message.
`removeStock` passes `rethrow: false`, because the list shows its error inline instead of in a form.

**Before** (`useStocks`, two of the three):

```js
async function addStock(stock) {
  setActionError(null);
  try {
    const created = await createStock(stock);
    setStocks((current) => [...current, created]);
  } catch (err) {
    setActionError(`Could not add ${stock.ticker}: ${err.message}`);
    throw err;
  }
}

async function removeStock(id) {
  setActionError(null);
  try {
    await deleteStock(id);
    setStocks((current) => current.filter((s) => s.id !== id));
  } catch (err) {
    setActionError(`Could not delete stock: ${err.message}`);
  }
}
```

**After** (`useStocks`):

```js
async function runAction(action, failurePrefix, { rethrow = true } = {}) {
  setActionError(null);
  try {
    return await action();
  } catch (err) {
    setActionError(`${failurePrefix}: ${err.message}`);
    if (rethrow) {
      throw err;
    }
    return undefined;
  }
}

function addStock(stock) {
  return runAction(async () => {
    const created = await createStock(stock);
    setStocks((current) => [...current, created]);
  }, `Could not add ${stock.ticker}`);
}

function removeStock(id) {
  return runAction(
    async () => {
      await deleteStock(id);
      setStocks((current) => current.filter((s) => s.id !== id));
    },
    'Could not delete stock',
    { rethrow: false },
  );
}
```

**Tests:** `useStocks.test.js` (9 tests) covers loading, a load error, add/edit/remove, the error message
and rethrow for a failed add or edit, a failed delete that does not throw, and clearing the previous error
after a success.

**Commit:** [ff6802e](https://github.com/justinsaphier/alpha-draft/commit/ff6802e) — SCRUM-34: Extract shared error handling in useStocks into runAction

## SCRUM-35: Consolidate StockForm field state into useStockFormFields hook

**Smell:** Duplicated Code (with a Data Clump). `StockForm` kept `ticker`, `name` and `sector` in three
separate `useState` calls that always travelled together. Each input had its own copy of the same
`onChange` (set the field, then clear its error), and resetting the form set each field one by one.

**Refactoring:** Extract Function into a custom hook. `useStockFormFields` keeps every field in one
`values` object with its `errors`. One `handleChange(field)` serves every input, and `reset()` clears
the form in one call.

**Before** (`StockForm`):

```jsx
const [ticker, setTicker] = useState(initialStock.ticker);
const [name, setName] = useState(initialStock.name);
const [sector, setSector] = useState(initialStock.sector);
const [errors, setErrors] = useState({});

function clearError(field) {
  setErrors((current) => ({ ...current, [field]: undefined }));
}

<input
  value={ticker}
  onChange={(e) => {
    setTicker(e.target.value);
    clearError('ticker');
  }}
/>
// ...the same onChange again for name and sector

// after a successful add
setTicker('');
setName('');
setSector(SECTORS[0]);
```

**After** (`StockForm`):

```jsx
const { values, errors, setErrors, handleChange, reset } = useStockFormFields({
  ticker: initialStock.ticker,
  name: initialStock.name,
  sector: initialStock.sector,
});

<input value={values.ticker} onChange={handleChange('ticker')} />

// after a successful add
reset(EMPTY_STOCK);
```

**After** (`useStockFormFields`):

```js
function useStockFormFields(initialValues) {
  const [values, setValues] = useState(initialValues);
  const [errors, setErrors] = useState({});

  function handleChange(field) {
    return (e) => {
      const { value } = e.target;
      setValues((current) => ({ ...current, [field]: value }));
      setErrors((current) => ({ ...current, [field]: undefined }));
    };
  }

  function reset(nextValues = initialValues) {
    setValues(nextValues);
    setErrors({});
  }

  return { values, errors, setErrors, handleChange, reset };
}
```

**Tests:** `useStockFormFields.test.js` covers the starting values, updating only the changed field,
clearing only that field's error, and `reset`. The existing `StockForm` tests are unchanged and still pass.

**Commit:** [2510143](https://github.com/justinsaphier/alpha-draft/commit/2510143) — SCRUM-35: Consolidate StockForm field state into useStockFormFields hook

## SCRUM-36: Extract sort/filter controls from StockList into StockListControls

**Smell:** Large Class (an oversized component) and Duplicated Code. `StockList` rendered the stock cards
and also built both dropdowns above them. The sort and filter dropdowns were the same markup written twice:
a label, then a `<select>` with one `<option>` per strategy.

**Refactoring:** Extract Class (Extract Component). The dropdowns moved into `StockListControls`, which
only renders the chosen keys and reports changes. `StockList` still owns the state. Inside it, the
repeated markup became one `StrategySelect` component used twice.

**Before** (`StockList`):

```jsx
<div className="stock-list-controls">
  <label htmlFor="stock-sort">Sort by</label>
  <select id="stock-sort" value={sortKey} onChange={(e) => setSortKey(e.target.value)}>
    {Object.entries(SORT_STRATEGIES).map(([key, strategy]) => (
      <option key={key} value={key}>{strategy.label}</option>
    ))}
  </select>

  <label htmlFor="stock-filter">Filter by sector</label>
  <select id="stock-filter" value={filterKey} onChange={(e) => setFilterKey(e.target.value)}>
    {Object.entries(FILTER_STRATEGIES).map(([key, strategy]) => (
      <option key={key} value={key}>{strategy.label}</option>
    ))}
  </select>
</div>
```

**After** (`StockList`):

```jsx
<StockListControls
  sortKey={sortKey}
  filterKey={filterKey}
  onSortChange={setSortKey}
  onFilterChange={setFilterKey}
/>
```

**After** (`StockListControls`):

```jsx
function StrategySelect({ id, label, strategies, value, onChange }) {
  return (
    <>
      <label htmlFor={id}>{label}</label>
      <select id={id} value={value} onChange={(e) => onChange(e.target.value)}>
        {Object.entries(strategies).map(([key, strategy]) => (
          <option key={key} value={key}>{strategy.label}</option>
        ))}
      </select>
    </>
  );
}

function StockListControls({ sortKey, filterKey, onSortChange, onFilterChange }) {
  return (
    <div className="stock-list-controls">
      <StrategySelect id="stock-sort" label="Sort by" strategies={SORT_STRATEGIES}
        value={sortKey} onChange={onSortChange} />
      <StrategySelect id="stock-filter" label="Filter by sector" strategies={FILTER_STRATEGIES}
        value={filterKey} onChange={onFilterChange} />
    </div>
  );
}
```

**Tests:** `StockListControls.test.jsx` covers one option per strategy, showing the selected keys, and
reporting a new sort key and a new filter key. The existing `StockList` behaviour is unchanged.

**Commit:** [5f4959f](https://github.com/justinsaphier/alpha-draft/commit/5f4959f) — SCRUM-36: Extract sort/filter controls from StockList into StockListControls

## SCRUM-37: Simplify error parsing and make API URL configurable in stockService

**Smell:** Long Function mixing two jobs, plus a hard-coded value. `toApiError` read the response body
and also decided the error message, so the message rules could only be tested with a real `Response`.
The backend URL was fixed to `http://localhost:8080`, so the frontend could not point at a deployed backend.

**Refactoring:** Split Phase / Extract Function. Reading the body stays in `request`, and building the
error moved into the pure function `parseErrorBody(status, body)`, which can be tested on its own. The
base URL now comes from a Vite environment variable, with the local backend as the default.

**Before** (`stockService`):

```js
const API_BASE_URL = 'http://localhost:8080';

async function toApiError(response) {
  let body = null;
  try {
    body = await response.json();
  } catch {
    // No JSON body; use the generic message below.
  }

  const fieldErrors = body && body.errors && typeof body.errors === 'object' ? body.errors : {};
  const hasFieldErrors = Object.keys(fieldErrors).length > 0;
  const message =
    (body && typeof body.message === 'string' && body.message) ||
    (hasFieldErrors ? 'Please fix the highlighted fields.' : `Request failed: ${response.status}`);

  return new ApiError(response.status, message, fieldErrors);
}

// in request
if (!response.ok) {
  throw await toApiError(response);
}
```

**After** (`stockService`):

```js
export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080';

export function parseErrorBody(status, body) {
  const fieldErrors = body?.errors && typeof body.errors === 'object' ? body.errors : {};
  const hasFieldErrors = Object.keys(fieldErrors).length > 0;
  const backendMessage = typeof body?.message === 'string' ? body.message : '';
  const message =
    backendMessage || (hasFieldErrors ? 'Please fix the highlighted fields.' : `Request failed: ${status}`);

  return new ApiError(status, message, fieldErrors);
}

// in request
if (!response.ok) {
  const body = await response.json().catch(() => null);
  throw parseErrorBody(response.status, body);
}
```

**Tests:** `parseErrorBody.test.js` covers field errors with the default message, preferring the backend's
message, a null body, ignoring a malformed `errors` or `message`, the default base URL, and `getStocks`,
`updateStock` and `deleteStock` against a mocked `fetch`.

**Commit:** [0e0da27](https://github.com/justinsaphier/alpha-draft/commit/0e0da27) — SCRUM-37: Simplify error parsing and make API URL configurable in stockService
