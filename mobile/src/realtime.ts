import { Client, IMessage } from "@stomp/stompjs";
import { API_URL } from "./api";

function websocketUrl(): string {
  const url = new URL(API_URL);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  url.pathname = `${url.pathname.replace(/\/api\/?$/, "").replace(/\/+$/, "")}/ws-service`;
  return url.toString();
}

export function connectToAppointmentUpdates(
  onNotice: (notice: unknown) => void,
): () => void {
  let client: Client;
  try {
    client = new Client({
      brokerURL: websocketUrl(),
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      debug: () => undefined,
      onConnect: () => {
        client.subscribe("/topic/appointments", (message: IMessage) => {
          try {
            onNotice(JSON.parse(message.body));
          } catch {
            onNotice(message.body);
          }
        });
      },
    });
  } catch {
    return () => undefined;
  }

  client.activate();
  return () => {
    void client.deactivate();
  };
}
