
#include <WiFi.h>

/*  Wi-Fi AP  */
const char* ssid     = "nothing-v3";
const char* password = "12345678";

/* Pins & sensor config */
const int   UV_PIN   = 36;    // GPIO36 (ADC1_CH0 / VP)
const int   UV_EN    = 33;    // tie ML8511 EN here, or wire EN to 3V3 and ignore this pin
const float VREF     = 3.3f;  // full-scale with ADC_11db attenuation

/* Calibration
   Use your indoor "no-UV" voltage (you measured ~1.02 V).
   SCALE_MW maps (V - BASELINE) -> mW/cm² (approx conversion)
*/
const float BASELINE = 1.02f;
const float SCALE_MW = 15.0f;

/*  Estimated UV Index 
   UV Index formula here is heuristic. ML8511 primarily senses UVA, not full weighted UV spectrum.
   K_UVI can be tuned outdoors at noon to match reference UVI from a weather source.
*/
const float K_UVI = 4.0f;  // adjust after outdoor testing

WiFiServer server(80);

/* ===== Helpers ===== */
float readVolts() {
  int raw = analogRead(UV_PIN);   // 0..4095
  return (raw / 4095.0f) * VREF;  // volts
}
float uvMw(float v) {
  float mw = (v - BASELINE) * SCALE_MW;
  return mw < 0 ? 0 : mw;
}
float uvIndexFromMw(float mw) {
  float uvi = mw * K_UVI;
  return uvi < 0 ? 0 : uvi;
}
const char* riskLabel(float uvi) {
  if (uvi < 3.0)  return "Low";
  if (uvi < 6.0)  return "Moderate";
  if (uvi < 8.0)  return "High";
  if (uvi < 11.0) return "Very High";
  return "Extreme";
}
const char* riskColor(float uvi) {
  if (uvi < 3.0)  return "#2ecc71"; // green
  if (uvi < 6.0)  return "#f1c40f"; // yellow
  if (uvi < 8.0)  return "#e67e22"; // orange
  if (uvi < 11.0) return "#e74c3c"; // red
  return "#8e44ad";                 // purple
}

/* ===== JSON Response ===== */
void sendJson(WiFiClient& c, float v, float uv) {
  float uvi = uvIndexFromMw(uv);
  c.println("HTTP/1.1 200 OK");
  c.println("Content-Type: application/json");
  c.println("Access-Control-Allow-Origin: *"); // allow Android/web
  c.println("Cache-Control: no-cache, no-store, must-revalidate");
  c.println("Connection: close");
  c.println();
  c.print("{\"voltage\":"); c.print(v, 3);
  c.print(",\"uv\":");      c.print(uv, 2);
  c.print(",\"uvi\":");     c.print(uvi, 1);
  c.print(",\"risk\":\"");  c.print(riskLabel(uvi)); c.print("\"}");
  c.println();
}

/*  HTML Response  */
void sendHtml(WiFiClient& c, float v, float uv) {
  float uvi = uvIndexFromMw(uv);
  const char* rc = riskColor(uvi);
  const char* rl = riskLabel(uvi);

  c.println("HTTP/1.1 200 OK");
  c.println("Content-Type: text/html; charset=utf-8");
  c.println("Access-Control-Allow-Origin: *");
  c.println("Cache-Control: no-cache, no-store, must-revalidate");
  c.println("Connection: close");
  c.println();

  c.println(
    "<!doctype html><html><head><meta name=viewport content='width=device-width,initial-scale=1'>"
    "<title>ESP32 UV</title>"
    "<style>"
    "body{font-family:sans-serif;max-width:640px;margin:24px auto;padding:0 16px}"
    "h1{margin:0 0 8px}.muted{color:#666}"
    ".chip{display:inline-block;padding:6px 12px;border-radius:999px;color:#fff;font-weight:700}"
    ".row{margin:10px 0}"
    "</style></head><body>"
  );
  c.println("<h1>ESP32 UV Monitor </h1>");
  c.print("<div class='row'>Voltage: <b><span id='v'>");  c.print(v,3);   c.println("</span> V</b></div>");
  c.print("<div class='row'>UV (mW/cm²): <b><span id='u'>"); c.print(uv,2); c.println("</span></b></div>");
  c.print("<div class='row'>UV Index (est): <b><span id='uvi'>"); c.print(uvi,1);
  c.println("</span></b> <span id='risk' class='chip' style='background:");
  c.print(rc);
  c.print("'>"); c.print(rl); c.println("</span></div>");
  c.println("<p class='muted'>Auto-updates every 0.75 s • JSON at <code>/uv</code> or <code>/uv.json</code></p>");

  // Live polling via Javascript
  c.println(
    "<script>"
    "function setRisk(uvi){"
    " let label='Low', color='#2ecc71';"
    " if(uvi>=3&&uvi<6){label='Moderate';color='#f1c40f';}"
    " else if(uvi>=6&&uvi<8){label='High';color='#e67e22';}"
    " else if(uvi>=8&&uvi<11){label='Very High';color='#e74c3c';}"
    " else if(uvi>=11){label='Extreme';color='#8e44ad';}"
    " document.getElementById('risk').textContent=label;"
    " document.getElementById('risk').style.background=color;"
    "}"
    "setInterval(async()=>{"
    " try{const r=await fetch('/uv.json',{cache:'no-store'});"
    " const j=await r.json();"
    " document.getElementById('v').textContent=j.voltage.toFixed(3);"
    " document.getElementById('u').textContent=j.uv.toFixed(2);"
    " document.getElementById('uvi').textContent=j.uvi.toFixed(1);"
    " setRisk(j.uvi);"
    " }catch(e){}"
    "},750);"
    "</script>"
  );

  c.println("</body></html>");
}

/* ===== Setup ===== */
void setup() {
  Serial.begin(115200);
  delay(300);
  Serial.println("\nBooting... [v3+UVI]");

  // Enable sensor (if EN tied to GPIO33)
  pinMode(UV_EN, OUTPUT);
  digitalWrite(UV_EN, HIGH);

  // Setup ADC
  analogReadResolution(12);                  // 0..4095
  analogSetPinAttenuation(UV_PIN, ADC_11db); // ~0..3.3 V

  // Start Wi-Fi AP
  if (!WiFi.softAP(ssid, password)) {
    Serial.println("AP Creation Failed");
    while (true) delay(100);
  }
  Serial.print("AP IP address: "); Serial.println(WiFi.softAPIP());
  server.begin();
  Serial.println("HTTP server started");
}

/* ===== Main loop ===== */
void loop() {
  WiFiClient client = server.available();
  if (!client) return;

  // Read request headers
  String req;
  unsigned long t0 = millis();
  while (client.connected() && millis() - t0 < 1500) {
    while (client.available()) {
      char ch = client.read();
      req += ch;
      if (req.endsWith("\r\n\r\n")) goto respond;
    }
  }

respond:
  // For debugging:
  int eol = req.indexOf('\r');
  String first = eol > 0 ? req.substring(0, eol) : req;
  Serial.print("REQ: "); Serial.println(first);

  float v   = readVolts();
  float uv  = uvMw(v);
  float uvi = uvIndexFromMw(uv);
  Serial.print("RESP: v="); Serial.print(v,3);
  Serial.print(" V, uv=");  Serial.print(uv,2);
  Serial.print(" mW/cm², uvi="); Serial.println(uvi,1);

  // Serve JSON on both /uv and /uv.json
  if (req.startsWith("GET /uv.json ") || req.startsWith("GET /uv ")) {
    sendJson(client, v, uv);
  } else {
    sendHtml(client, v, uv);
  }
  client.stop();
}