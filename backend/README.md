# Agnispere AI Call Server

This backend receives emergency contacts from the Android app and starts parallel Twilio Studio executions for each contact.

## 1. Install dependencies

```powershell
cd backend
npm install
```

## 2. Configure environment

Create a `.env` file in `backend/` based on `.env.example`.

Required values:

- `TWILIO_ACCOUNT_SID`
- `TWILIO_AUTH_TOKEN`
- `TWILIO_STUDIO_FLOW_SID`
- `TWILIO_CALLER_NUMBER`

## 3. Start the server

```powershell
npm start
```

The default server URL is:

```text
http://localhost:8787
```

Health check:

```text
GET /health
```

Bulk emergency call endpoint:

```text
POST /api/emergency/call-all
```

## Sample request body

```json
{
  "source": "agnispere_android",
  "campaign_type": "parallel_emergency_voice_alert",
  "triggered_at": 1715600000000,
  "message_text": "Emergency message text",
  "message_language": "mr-IN",
  "voice_mode": "tts_or_ai_voice",
  "parallel_call": true,
  "contact_count": 2,
  "user_id": "demo-user",
  "user_name": "Ashish",
  "contacts": [
    {
      "name": "Contact One",
      "phone": "+918668296706"
    },
    {
      "name": "Contact Two",
      "phone": "+919999999999"
    }
  ]
}
```

## Android app connection

If you test on the Android emulator, use:

```text
http://10.0.2.2:8787/api/emergency/call-all
```

If you test on a physical phone, replace `10.0.2.2` with your computer's local network IP.
