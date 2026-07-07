# CSP Solver Design Notes

A constraint-satisfaction engine built from scratch in Java with Spring Boot, exposed over REST and WebSocket. This document explains the architecture and the reasoning behind the main design decisions.

## Architecture

| Layer | Location | Responsibility |
|---|---|---|
| Search | `solver/backtracking/` | Recursive backtracking with metrics, timeout, and cancellation |
| Propagation | `core/propagation/` | Forward checking (runtime default) and AC-3 (preprocessing) |
| Heuristics | `heuristics/` | Variable ordering (MRV, degree, Dom/WDeg) and value ordering (LCV) |
| Model | `core/model/` | Constraint interface, BitSet-backed domains, constraint network, rollback trail |
| Problems | `problems/` | N-Queens, Sudoku, graph coloring |
| API | `api/` | REST controllers, OpenAPI, benchmarking |
| WebSocket | `websocket/` | STOMP progress streaming during a solve |

## Design decisions

### Generic constraint model
Constraints implement a `Constraint` interface with binary and global bases, so search is decoupled from problem semantics. Any relation that implements consistency checking and revision plugs in. This is what lets N-Queens, Sudoku, and graph coloring share one solver, and it is the natural extension point for new problems.

### BitSet-backed domains with a rollback trail
Domains are BitSets, which give constant-time membership and removal and a cheap snapshot. Backtracking uses a trail (`core/model/DomainTrail.java`): each search node records only the domains that forward checking actually mutates and rolls back exactly those. This replaced an earlier approach that copied the full map of all variables' domains at every node, which was `O(n)` allocation per node regardless of how few domains changed. The trail makes each node roughly twice as cheap.

### Forward checking as the default propagator, AC-3 as preprocessing
Forward checking touches only the neighbors of the just-assigned variable, so it is cheap and prunes well per unit of work. AC-3 runs once as preprocessing to establish arc consistency before search. Maintaining full arc consistency during search (MAC) prunes more but re-runs AC-3 at every node; forward checking with good variable ordering keeps the search tree small enough that it is the better default here.

### Fail-first variable ordering, including Dom/WDeg
MRV with a degree tie-break selects the most constrained variable first to fail fast and shrink the tree. Dom/WDeg goes further: it learns a weight on each constraint that causes a domain wipeout and steers search toward the genuinely hard sub-problems. This adaptive, conflict-directed ordering is the strongest heuristic in the engine.

### Two solver strategies for two regimes
Systematic backtracking is complete: it can prove unsatisfiability and enumerate all solutions, and it is the right tool for small and medium instances. For large N-Queens where systematic search thrashes, a min-conflicts local search places 1000 queens in milliseconds, at the cost of being incomplete. The API selects the strategy by instance size. These are genuinely different tools, not the same algorithm tuned; the performance characteristics are documented honestly in the README.

### Search completeness
Value ordering snapshots the candidate values rather than aliasing the live domain, so a variable's alternatives are not corrupted by pruning applied while exploring the first candidate. An earlier version aliased the live domain, which silently made the search incomplete. Correctness here takes priority over the smaller search tree the bug produced.

### Stateless REST plus WebSocket streaming
REST controllers are stateless and construct a fresh solver per request, which is trivially concurrent. A STOMP WebSocket endpoint attaches an event publisher to a solve so a subscribed client receives search-progress events in real time, which is the natural fit for streaming a long-running solve.

## Testing

The suite covers the domain data structure, the real solver on N-Queens and Sudoku, the REST API, the graph-coloring endpoint, and direct unit tests for the named algorithms: AC-3 domain reduction, forward-checking wipeout detection, MRV selection, and Dom/WDeg weight updates shifting selection. The WebSocket publisher is exercised through a real solve. Run with `mvn test`.

## Known limitations and future work
- Systematic backtracking is instance-sensitive under natural value ordering; it is comfortable to roughly N=150 for N-Queens, and larger instances are served by the min-conflicts path.
- Map coloring and cryptarithmetic exist as constraint models but are not exposed as REST endpoints; they are documented as library-only.
- MAC is implemented but not wired as a selectable runtime propagator; exposing it would allow measuring the AC-3-during-search tradeoff directly.
