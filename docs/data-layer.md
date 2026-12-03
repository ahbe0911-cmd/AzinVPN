# Phase 2 data architecture

```
Import UI (phase 4) -> ServerRepository -> LinkParser -> SecretStore -> Room
Subscription UI -> SubscriptionRepository -> SubscriptionClient -> SubscriptionParser
                           |                 HTTPS / bounded response
                           v
                  transaction -> Room -> Flow -> UI
WorkManager -> HiltWorker -> SubscriptionRepository.refreshAll
DataStore -> RefreshScheduler -> unique periodic / app-open jobs
Phase 3 core -> ServerRepository.profile(id) -> parsed profile + original URI
```

Subscription identities use UUID group IDs, and server identity is scoped to group (or manual). A keyed fingerprint includes protocol, normalized host, port, credential and sorted scalar options; display label changes preserve ID and favorite. Invalid items are counted; partial updates merge and keep prior rows. A failed or empty response records a short error code, not URLs or credentials. A valid complete response removes obsolete rows. Network I/O is outside the DB transaction. Revision checks prevent an old URL response from overriding an edited group. All refreshes are serialized within the application process. Do not run these repositories from another process without adding cross-process refresh coordination.

The native engine must independently validate supported options, TLS verification, routing and DNS policy. Import success is not a connection success. The engine is not linked in phase 2. Real latency measurement is not yet implemented; the repository only persists measurements supplied by future engine code.
