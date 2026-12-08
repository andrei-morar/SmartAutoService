# Smart Auto Service — diagrame de arhitectură

## Diagrama bloc

```mermaid
flowchart LR
    Web[Vue 3 + Vuetify\nStaff console]
    Mobile[Expo React Native\nClient app]
    Api[Spring Boot REST API]
    Ws[Spring STOMP endpoint\n/ws-service]
    Auth[JWT authentication\nCLIENT / MECHANIC / ADMIN]
    Ollama[Ollama local\nllama3.2:3b]
    Db[(MySQL\n9 relații JPA)]

    Web -->|JWT + Axios /api| Api
    Mobile -->|JWT + Axios /api/mine| Api
    Web <-->|JWT + STOMP /topic/appointments| Ws
    Mobile <-->|JWT + STOMP /user/queue/notifications| Ws
    Api --> Auth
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

    Client -->|se înregistrează și se autentifică| System
    Client -->|adaugă vehicule în contul propriu| System
    Client -->|creează și urmărește propriile programări| System
    Client -->|consultă facturile proprii și primește notificări| System
    Mechanic -->|înregistrează simptome și coduri OBD-II| System
    Mechanic -->|cere diagnoza AI și verifică raportul| System
    Mechanic -->|alocă piese și finalizează lucrarea| System
    Admin -->|gestionează utilizatori, rampe și catalog| System
    Admin -->|consultă facturi și analize| System
    System -->|notificări private prin STOMP| Client
    System -->|board live prin STOMP| Mechanic
```

## Diagrama secvențială — diagnoza AI

```mermaid
sequenceDiagram
    actor Mechanic as Mecanic
    participant Web as Vue / Mobile client
    participant API as Spring Boot API
    participant DB as MySQL
    participant AI as Ollama llama3.2:3b
    participant WS as STOMP (staff topic + client queue)

    Mechanic->>Web: Selectează programarea și trimite codurile OBD-II
    Web->>API: POST /api/diagnostics/ai-analyze/{appointmentId}
    API->>DB: Citește vehiculul, simptomele și raportul cu codurile
    DB-->>API: Datele programării + descrieri DTC disponibile
    API->>AI: POST /api/generate (context 4096, rezultate JSON cerute)
    AI-->>API: Cauze probabile, verificări, piese sugerate + tokeni
    API->>DB: Salvează raportul și setează IN_DIAGNOSIS
    API-->>WS: Publică evenimente după commit
    WS-->>Web: DIAGNOSIS_READY + STATUS_CHANGED pe topicul personalului
    WS-->>Mobile: DIAGNOSIS_READY + STATUS_CHANGED doar către clientul proprietar
    API-->>Web: Răspunsul structurat al diagnozei
    Web-->>Mechanic: Afișează raportul și permite alocarea pieselor
```
