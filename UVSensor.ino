/* COEN/ ELEC 390 Team 5 
  Sensor: GYML 8511 UV Sensor
  Board: SparkFun ESP32 WIFI + Bluetooth

*/
const int   UV_PIN = 34;
const float Vref = 3.3;  
const int   adc = 4095; // 12-bit ADC

void setup() {

  analogReadResolution(12);
  analogSetPinAttenuation(UV_PIN, ADC_11db); //  0–3.3 V range for Vdd (ref) set to 3.3 V

  // set serial communication at 9600 bits per seconds
  Serial.begin(9600);
}

void loop() {
    int sensor_value = analogRead(UV_PIN); // reading value from sensor


    // mapping with an analog reading from 0 to 4095 for a voltage of 0 to 3.3V 
    float voltage = (sensor_value * Vref) / adc; 

    float intensity = (voltage - 1) / 0.1;   // (voltage -1 ) -> Case: Zero UV voltage. | division by 0.1 for mapping
    if (intensity < 0) {
      intensity = 0;
    }

    float uvIndex = intensity * 25; // converting irradiance into UV index


    Serial.print("UV Index: ");
    Serial.println(uvIndex);

    delay(500);
  }
