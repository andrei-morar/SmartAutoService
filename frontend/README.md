# WorkshopOS web client

Vue 3 + Vuetify workshop console for vehicle, appointment, parts, and service-bay management; AI diagnostics; live service tracking; and invoice review.

## Run locally

```sh
npm install
npm run dev
```

The client uses `http://localhost:8080/api` and `ws://localhost:8080/ws-service` by default. Override these with `VITE_API_URL` and `VITE_WS_URL` in a local `.env` file (see `.env.example`). The API must allow requests from the Vite development origin.

CRUD views use the REST resources documented by the service. The diagnostic console posts symptoms and OBD codes to the selected appointment analysis endpoint, then supports `/summary`, `/usage`, and suggested-part assignment. The service board subscribes to `/topic/appointments`. Estimate totals are previewed in the browser; finalization and invoice creation remain authoritative on the API.
