# Codex-Bridge

Kleiner Dienst für den Heimserver. Er nimmt Bildaufträge der oneOS-App an und lässt sie von der offiziellen Codex CLI zeichnen, die mit deinem ChatGPT-Konto angemeldet ist. Die Bilder zählen zum Codex-Kontingent deines Abos.

## Einrichten

Voraussetzung ist Docker mit Compose.

```bash
cd bridge
cp .env.example .env          # BRIDGE_ADDRESS auf die Adresse des Heimservers setzen
docker compose build
docker compose run --rm bridge node src/main.js login
docker compose up -d
docker compose exec bridge node src/main.js pair
```

`login` zeigt einen Link und einen Code für die Anmeldung bei ChatGPT. Falls die Geräteanmeldung im Konto ausgeschaltet ist, lässt sie sich in den Sicherheitseinstellungen von ChatGPT einschalten.

`pair` zeigt den QR-Code. In der App unter **Einstellungen → Anbieter → Codex-Bridge** scannen. Adresse, Token und Fingerabdruck stehen darunter und lassen sich auch von Hand eingeben.

## Einstellungen

| Variable | Standard | Bedeutung |
| --- | --- | --- |
| `BRIDGE_ADDRESS` | – | Adresse für das Handy, immer mit `https` |
| `BRIDGE_PORT` | `8787` | Port auf dem Heimserver |
| `BRIDGE_PARALLEL` | `2` | Gleichzeitige Codex-Aufrufe |
| `BRIDGE_TIMEOUT_SECONDS` | `420` | Abbruch eines Auftrags |
| `BRIDGE_BEHIND_PROXY` | `false` | `true`, wenn ein Reverse-Proxy mit gültigem Zertifikat davor steht |

## Sicherheit

- Jede Anfrage braucht das Token. Es entsteht beim ersten Start und liegt mit dem Zertifikat und der Codex-Anmeldung im Volume `data`.
- Die Verbindung ist verschlüsselt. Die App vertraut genau dem Zertifikat, dessen Fingerabdruck im QR-Code steht.
- Ein Auftrag besteht aus einer Beschreibung, einem PNG und höchstens sechs Referenzbildern. Andere Felder führen zur Ablehnung.
- Die Beschreibung erreicht Codex nur über die Standardeingabe. Shell, Browser, Apps und weitere Werkzeuge sind abgeschaltet, die Sandbox steht auf `read-only`.
- Von unterwegs sollte die Bridge nur über ein VPN erreichbar sein. Den Port nicht im Router öffnen.

Neues Token und neues Zertifikat:

```bash
docker compose exec bridge rm /data/token /data/tls-key.pem /data/tls-cert.pem
docker compose restart bridge
docker compose exec bridge node src/main.js pair
```

## Schnittstelle

Alle Aufrufe tragen `Authorization: Bearer <Token>`.

| Aufruf | Antwort |
| --- | --- |
| `GET /v1/status` | `{"version":1,"codex":"ready","parallel":2,"open":0}`; `codex` ist `ready`, `login_required` oder `missing` |
| `POST /v1/jobs` mit `{"prompt":"…","image":"<PNG als Base64>","references":["<JPEG als Base64>"]}`, `references` ist optional | `202` mit `id` und `state` |
| `GET /v1/jobs/{id}` | `state` ist `queued`, `running`, `done` oder `failed`, bei `failed` steht der Grund in `problem` |
| `GET /v1/jobs/{id}/image` | Das PNG. Danach ist der Auftrag gelöscht |
| `DELETE /v1/jobs/{id}` | Bricht ab und löscht |

## Entwickeln

```bash
npm install
npm test
```

Die Tests nutzen `fixtures/fake-codex.js` anstelle der CLI.
