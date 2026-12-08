# Smart Auto Service cu Asistent AI de Diagnoză Tehnică

[Diagramele de arhitectură, use-case și secvență](./docs/diagrams.md)

### Description

Aplicație distribuită pentru gestionarea activității unui service auto. Recepția înregistrează clienți, vehicule și programări; mecanicul urmărește lucrarea, folosește diagnoza AI ca suport și confirmă reparația; aplicațiile web și mobile afișează starea și informațiile de service.

Arhitectura conține:

- Backend Java 17+ cu Spring Boot REST, JPA/Hibernate, MySQL și WebSocket STOMP.
- Interfață web Vue 3, Vuetify 3 și Axios.
- Aplicație mobilă React Native cu Expo Go.
- Server local Ollama cu modelul `llama3.2:3b`.

### Timeline și progres

<details>
  <summary><b>Etapele proiectului</b></summary>

1. Alegerea temei și analiza cerințelor — **realizat**.
2. Server Spring Boot, model relațional MySQL și API REST — **realizat**.
3. Frontend Vue 3 + Vuetify — **realizat**.
4. Integrare AI locală cu Ollama și comenzile `/summary`, `/usage` — **realizat**.
5. Aplicație mobilă Expo Go — **realizat**.
6. Integrare și verificări — **realizat**: backend tests, build web, Expo typecheck/doctor și export iOS/Android.
7. Prezentarea proiectului — **de pregătit**; cerința profesorului este să nu se tipărească materiale.

</details>

### Key Concepts

- [Java și JDK](https://www.scaler.com/topics/java/how-java-program-works/)
- [Spring Framework și dependency injection](https://docs.spring.io/spring-framework/reference/core/beans/introduction.html)
- [API și endpoint-uri](https://www.postman.com/what-is-an-api/)
- [HTTP și metodele REST](https://restfulapi.net/http-methods/): GET, POST, PUT, DELETE
- [SQL și operații CRUD](https://www.freecodecamp.org/news/crud-operations-explained/)
- [ORM, JPA și Hibernate](https://www.baeldung.com/jpa-vs-hibernate)
- WebSocket, STOMP, JSON și comunicarea HTTP între servicii
- [Ollama](https://ollama.com/) pentru inferență AI locală

### Tools

Necesare:

- JDK 17+
- Apache Maven
- MySQL 8+ sau Docker Desktop cu Docker Compose
- Node.js LTS și npm
- Ollama
- Expo Go pe iPhone sau Android

Opționale pentru dezvoltare:

- IntelliJ IDEA sau Visual Studio Code
- Postman pentru testarea endpoint-urilor
- MySQL Workbench pentru inspectarea bazei de date

Verifică instalările din PowerShell:

```powershell
java --version
mvn.cmd --version
node --version
npm.cmd --version
docker --version
```

### Backend setup: Spring Boot + MySQL

Deschide terminale PowerShell separate pentru serviciile care trebuie să rămână active. Folosim `mvn.cmd`, `npm.cmd` și `npx.cmd` ca să evităm restricțiile PowerShell asupra scripturilor `.ps1`.

#### 1. Pornește MySQL

Poți folosi o instalare locală MySQL sau serviciul din [compose.yaml](./compose.yaml). Pentru Docker, setează parole locale în terminal:

```powershell
$env:DB_USERNAME = 'smart_auto_service'
$env:DB_PASSWORD = '<parola-locală-a-aplicației>'
$env:MYSQL_ROOT_PASSWORD = '<parola-locală-root>'
docker compose up -d --wait mysql
```

Compose creează baza `smart_auto_service` și păstrează datele într-un volum. Pentru un server MySQL instalat separat, pornește serviciul și setează `DB_USERNAME` și `DB_PASSWORD` pentru un utilizator care poate crea tabele.

#### 2. Pornește backend-ul

Din rădăcina proiectului, setează valorile DB, datele inițiale ale administratorului și pornește Spring Boot:

```powershell
$env:DB_USERNAME = 'smart_auto_service'
$env:DB_PASSWORD = '<parola-locală-a-aplicației>'
$env:APP_ADMIN_EMAIL = 'admin@example.com'
$env:APP_ADMIN_PASSWORD = '<parolă-locală-de-minimum-12-caractere>'
# Generează o singură dată; păstrează aceeași valoare la reporniri și doar local.
$secretBytes = New-Object byte[] 48
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($secretBytes)
$env:JWT_SECRET = [Convert]::ToBase64String($secretBytes)
$rng.Dispose()
mvn.cmd -f backend\pom.xml spring-boot:run
```

La prima pornire, backend-ul creează administratorul dacă emailul nu există deja; nu resetează parola unui cont existent. Nu există credențiale implicite; păstrează emailul, parola și secretul JWT aceleași la reporniri și doar în mediul local. Folosește un alt email dacă valoarea de bootstrap există deja ca utilizator non-admin. API-ul este disponibil la `http://localhost:8080/api`. Hibernate creează/actualizează schema celor 9 tabele; nu este necesară modificarea manuală a bazei de date.

#### Teste backend

Rulează testele din rădăcina proiectului. Testul integrat folosește H2 în memorie și un răspuns Ollama mock-uit, fără să modifice baza MySQL locală:

```powershell
mvn.cmd -f backend\pom.xml test
```

### Frontend setup: Vue 3 + Vuetify 3

Pornește backend-ul mai întâi, apoi deschide un terminal separat:

```powershell
Set-Location frontend
npm.cmd install
npm.cmd run dev
```

Deschide URL-ul afișat de Vite (implicit `http://localhost:5173`) și autentifică-te cu utilizatorul de service `ADMIN` sau `MECHANIC`. Pentru alt host backend, configurează `VITE_API_URL` cu adresa completă a API-ului, de exemplu `http://localhost:8080/api`.

Pentru verificarea build-ului de producție:

```powershell
npm.cmd run build
```

### AI integration: Ollama local

Instalează Ollama și descarcă modelul:

```powershell
ollama pull llama3.2:3b
```

Ollama rulează de obicei ca serviciu local. Dacă nu rulează, pornește `ollama serve` într-un terminal separat. Backend-ul folosește `http://localhost:11434`, modelul `llama3.2:3b` și contextul `4096`, configurate în `backend/src/main/resources/application.properties`.

Consola AI folosește simptomele clientului și codurile OBD-II pentru a cere cauze probabile, verificări recomandate și piese sugerate. Rezultatul este consultativ și trebuie verificat de mecanic. Comenzile disponibile sunt `/summary` și `/usage`.

### Mobile app setup: React Native + Expo Go

Telefonul și calculatorul trebuie să fie pe aceeași rețea Wi-Fi. Copiază exemplul de configurare și înlocuiește IP-ul cu IPv4-ul calculatorului, obținut cu `ipconfig`:

```powershell
Set-Location mobile
Copy-Item .env.example .env
# Editează mobile\.env: EXPO_PUBLIC_API_URL=http://<IP-ul-calculatorului>:8080/api
npm.cmd install
npx.cmd expo start --clear
```

Nu folosi `localhost` în URL-ul mobil: pe telefon, `localhost` indică telefonul, nu calculatorul. Scanează codul QR cu Expo Go și lasă active atât backend-ul, cât și Metro. Dacă telefonul nu ajunge la API, permite traficul local către portul `8080` în firewall și verifică să nu fie activă izolarea dispozitivelor Wi-Fi.

La prima folosire, creează un cont de client din aplicația mobilă sau autentifică-te cu unul existent. Din secțiunea **My vehicles**, introdu VIN-ul și, dacă dorești completarea automată, confirmă explicit trimiterea lui către serviciul extern NHTSA vPIC și apasă **Decode VIN**. Aplicația trimite VIN-ul prin HTTPS și nu stochează căutarea; NHTSA poate păstra jurnale de acces conform propriilor politici. Răspunsul poate fi incomplet pentru vehicule europene/importate. Verifică și corectează marca, modelul și anul; codul motorului și kilometrajul trebuie introduse/verificate manual. Poți continua și fără decodare. Vehiculul este asociat automat contului autentificat. Apoi poți crea o programare pentru mașina proprie, urmări statusul și istoricul, primi notificări live și deschide aplicația de email pentru trimiterea detaliilor facturii. Clientul nu poate accesa datele altor clienți.

### Project requirements și progres

| Cerință | Ce este implementat |
|---|---|
| Bază de date relațională, minimum 8 tabele | **9 entități/tabele JPA** relaționate: users, vehicles, service_bays, appointments, dtc_catalog, diagnostic_reports, parts_inventory, work_order_parts, invoices. |
| Minimum 12 endpoint-uri CRUD | CRUD complet (listare, detaliu, creare, editare, ștergere) pentru users, vehicles, appointments, parts_inventory, dtc_catalog și service_bays. |
| Minimum 5 operații complexe și 2 custom queries | 6 operații: AI analyze, `/summary`/`/usage`, assign-part, finalize appointment, available-slots și top-faults. Interogări custom pentru sloturi disponibile și analytics/top faults/costuri. |
| Server activ: WebSocket/notifications | STOMP la `/ws-service`; `/topic/appointments` este rezervat personalului, iar clienții autentificați primesc notificări doar pe `/user/queue/notifications`. |
| Frontend cu minimum 10 funcționalități și 3 complexe | Dashboard; CRUD vehicule, programări, piese și rampe; filtrare programări/facturi; AI diagnostic console; live service board; deviz și factură. Funcționalități complexe: diagnoză AI, board live și flux deviz/finalizare. |
| Aplicație mobilă cu minimum 3 operații | Înregistrare/autentificare client și adăugare vehicul propriu; consultare și filtrare istoric/programări; creare programare cu simptome și coduri OBD-II; notificări live și email. |
| Autentificare și acces pe roluri | JWT pentru clienți și personal; API-ul de utilizatori este doar pentru administratori; resursele clientului sunt filtrate după proprietar; STOMP verifică tokenul și destinația abonării. |
| AI integrat | Ollama local `llama3.2:3b`; răspunsul se salvează în raportul de diagnoză și statusul programării se actualizează. |
| Documentație explicită | [Diagrama bloc, use-case și secvența diagnozei AI](./docs/diagrams.md), în Mermaid. |
| Utilizare fără alterare manuală a bazei | Înregistrările se creează prin API și interfață; schema este administrată de Hibernate în dezvoltare. |

### Other notes

- Proiectul este un monolit modular Spring Boot cu servicii locale; bonusul de microservicii/deploy nu este implementat.
- Aplicația este un prototip de dezvoltare, nu o instalare pregătită pentru producție. Schimbă `JWT_SECRET`, folosește HTTPS și protejează credențialele înainte de orice deploy public.
- Conturile publice pot fi create doar cu rolul `CLIENT`. Conturile de personal se creează prin administrator; nu expune variabilele de bootstrap sau endpointurile administrative.
- Build-ul web raportează un bundle JavaScript de peste 500 KB. Auditul mobile raportase 3 vulnerabilități moderate; nu s-a aplicat un downgrade forțat al Expo.
- Pentru prezentare, demonstrați funcționalitățile, codul și diagramele digital; nu tipăriți materiale.
