require("dotenv").config();

const express = require("express");
const twilio = require("twilio");

const app = express();
app.use(express.json({ limit: "1mb" }));

const {
  PORT = 8787,
  TWILIO_ACCOUNT_SID,
  TWILIO_AUTH_TOKEN,
  TWILIO_STUDIO_FLOW_SID,
  TWILIO_CALLER_NUMBER
} = process.env;

const requiredEnv = [
  "TWILIO_ACCOUNT_SID",
  "TWILIO_AUTH_TOKEN",
  "TWILIO_STUDIO_FLOW_SID",
  "TWILIO_CALLER_NUMBER"
];

function getMissingEnv() {
  return requiredEnv.filter((key) => {
    const value = process.env[key];
    if (!value || !value.trim()) return true;
    return value.includes("REPLACE_WITH") || value.includes("your_");
  });
}

function sanitizePhone(phone) {
  if (!phone) return "";
  const trimmed = String(phone).trim();
  const hasPlus = trimmed.startsWith("+");
  const digits = trimmed.replace(/[^0-9]/g, "");
  return hasPlus ? `+${digits}` : digits;
}

function isValidPhone(phone) {
  return /^\+?[0-9]{10,15}$/.test(phone);
}

app.get("/health", (_req, res) => {
  const missing = getMissingEnv();
  res.json({
    ok: missing.length === 0,
    service: "agnispere-ai-call-server",
    missingEnv: missing
  });
});

app.post("/api/emergency/call-all", async (req, res) => {
  const missing = getMissingEnv();
  if (missing.length > 0) {
    return res.status(500).json({
      ok: false,
      error: "Server is missing Twilio configuration.",
      missingEnv: missing
    });
  }

  const contacts = Array.isArray(req.body.contacts) ? req.body.contacts : [];
  const messageText = String(req.body.message_text || "").trim();
  const userId = String(req.body.user_id || "unknown");
  const userName = String(req.body.user_name || "unknown");

  if (contacts.length === 0) {
    return res.status(400).json({
      ok: false,
      error: "No contacts were provided."
    });
  }

  const normalizedContacts = contacts
    .map((contact, index) => ({
      index,
      name: String(contact.name || `Contact ${index + 1}`).trim(),
      phone: sanitizePhone(contact.phone || contact.number || "")
    }))
    .filter((contact) => isValidPhone(contact.phone));

  if (normalizedContacts.length === 0) {
    return res.status(400).json({
      ok: false,
      error: "No valid contact numbers were found."
    });
  }

  const client = twilio(TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN);

  try {
    const results = await Promise.allSettled(
      normalizedContacts.map((contact) =>
        client.studio.v2
          .flows(TWILIO_STUDIO_FLOW_SID)
          .executions.create({
            to: contact.phone,
            from: TWILIO_CALLER_NUMBER,
            parameters: JSON.stringify({
              contact_name: contact.name,
              message_text: messageText,
              user_id: userId,
              user_name: userName
            })
          })
      )
    );

    const executions = [];
    const failures = [];

    results.forEach((result, i) => {
      const contact = normalizedContacts[i];
      if (result.status === "fulfilled") {
        executions.push({
          name: contact.name,
          phone: contact.phone,
          execution_sid: result.value.sid,
          status: result.value.status || "started"
        });
      } else {
        failures.push({
          name: contact.name,
          phone: contact.phone,
          error: result.reason && result.reason.message ? result.reason.message : "Unknown Twilio error"
        });
      }
    });

    return res.json({
      ok: failures.length === 0,
      campaign_id: `agnispere-${Date.now()}`,
      flow_sid: TWILIO_STUDIO_FLOW_SID,
      requested_contacts: contacts.length,
      valid_contacts: normalizedContacts.length,
      started_calls: executions.length,
      failed_calls: failures.length,
      executions,
      failures
    });
  } catch (error) {
    return res.status(500).json({
      ok: false,
      error: error && error.message ? error.message : "Failed to start Twilio Studio executions."
    });
  }
});

app.listen(PORT, () => {
  console.log(`Agnispere AI call server running on port ${PORT}`);
});
