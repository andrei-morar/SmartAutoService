# Smart Auto Service — diagrame de arhitectură

## Diagrama bloc

```mermaid
flowchart LR
    Web[Vue 3 + Vuetify\nWeb client]
    Mobile[Expo React Native\nMobile client]
    Api[Spring Boot REST API]
    Ws[Spring STOMP endpoint\n/ws-service]
    Ollama[Ollama local\nllama3.2:3b]
    Db[(MySQL\n9 relații JPA)]

    Web -->|Axios /api| Api
    Mobile -->|Axios /api| Api
    Web <-->|STOMP /topic| Ws
    Mobile <-->|STOMP /topic| Ws
    Api -->|JPA / Hibernate| Db
    Api -->|HTTP /api/generate| Ollama
    Api --> Ws
```

## Diagrama use-case

```mermaid
flowchart LR
    Client[Client]
    Mechanic[Mecanic]
    Admin[Administrator]
    System((Smart Auto Service))

    Client -->|selectează un vehicul înregistrat| System
    Client -->|creează și urmărește programări| System
    Client -->|primește status și deviz| System
    Mechanic -->|înregistrează simptome și coduri OBD-II| System
    Mechanic -->|cere diagnoza AI și verifică raportul| System
    Mechanic -->|alocă piese și finalizează lucrarea| System
    Admin -->|gestionează utilizatori, rampe și catalog| System
    Admin -->|consultă facturi și analize| System
    System -->|trimite actualizări live prin STOMP| Client
    System -->|trimite actualizări live prin STOMP| Mechanic
```

## Diagrama secvențială — diagnoza AI

```mermaid
sequenceDiagram
    actor Mechanic as Mecanic
    participant Web as Vue / Mobile client
    participant API as Spring Boot API
    participant DB as MySQL
    participant AI as Ollama llama3.2:3b
    participant WS as STOMP /topic/appointments

    Mechanic->>Web: Selectează programarea și trimite codurile OBD-II
    Web->>API: POST /api/diagnostics/ai-analyze/{appointmentId}
    API->>DB: Citește vehiculul, simptomele și raportul cu codurile
    DB-->>API: Datele programării + descrieri DTC disponibile
    API->>AI: POST /api/generate (context 4096, rezultate JSON cerute)
    AI-->>API: Cauze probabile, verificări, piese sugerate + tokeni
    API->>DB: Salvează raportul și setează IN_DIAGNOSIS
    API-->>WS: Publică evenimente după commit
    WS-->>Web: DIAGNOSIS_READY + STATUS_CHANGED
    API-->>Web: Răspunsul structurat al diagnozei
    Web-->>Mechanic: Afișează raportul și permite alocarea pieselor
```
