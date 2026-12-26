package com.example.obdpulse.obd

import android.content.Context
import org.json.JSONArray

data class DtcInfo(
    val code: String,
    val title: String,
    val causes: String,
    val action: String,
    val symptoms: String = ""
)

/**
 * Offline fault-code table.
 *
 * Built-in short entries cover the most common codes. They are merged with
 * the OBDex generic set (9,533 codes for all makes, CC0 license) stored in
 * assets/obdex_generic.json. Manufacturer-specific codes that are not in the
 * offline set get a clear fallback and can be looked up online.
 */
object DtcDatabase {
    @Volatile
    private var offlineEntries: Map<String, DtcInfo> = emptyMap()

    private val builtIn: Map<String, DtcInfo> = buildMap {
        fun add(code: String, title: String, causes: String, action: String) {
            put(code, DtcInfo(code, title, causes, action))
        }

        add("P0100", "Mass air flow sensor circuit", "Open or shorted wiring to the MAF sensor; dirty or failed sensor.", "Check the MAF plug and wiring. Clean the sensor with MAF cleaner.")
        add("P0101", "Mass air flow sensor range or performance", "Dirty MAF sensor, air leak after the sensor, blocked air filter.", "Check the air intake for leaks. Clean or replace the MAF sensor.")
        add("P0102", "Mass air flow sensor circuit low input", "Air leak, dirty MAF sensor, shorted wiring.", "Check the intake hoses and the MAF connector.")
        add("P0103", "Mass air flow sensor circuit high input", "Shorted signal wire, faulty MAF sensor, wiring fault.", "Check the MAF wiring for damage.")
        add("P0106", "Manifold absolute pressure sensor range or performance", "Vacuum leak, faulty MAP sensor, clogged passage.", "Check vacuum hoses and the MAP sensor wiring.")
        add("P0107", "Manifold absolute pressure sensor low input", "Open reference wire, faulty MAP sensor.", "Test the MAP sensor connector and wiring.")
        add("P0108", "Manifold absolute pressure sensor high input", "Shorted signal wire, faulty MAP sensor.", "Test the MAP sensor connector and wiring.")
        add("P0110", "Intake air temperature sensor circuit", "Faulty or unplugged IAT sensor, wiring fault.", "Check the IAT sensor plug and wires.")
        add("P0113", "Intake air temperature sensor high input", "Open circuit in the IAT sensor wiring.", "Check the IAT sensor and its wiring.")
        add("P0115", "Engine coolant temperature sensor circuit", "Faulty coolant sensor, wiring fault, low coolant.", "Check the coolant level and the sensor wiring.")
        add("P0116", "Engine coolant temperature range or performance", "Sticking thermostat, faulty coolant sensor.", "Replace the thermostat if the engine warms up too slowly.")
        add("P0117", "Engine coolant temperature low input", "Shorted coolant sensor wiring, stuck open thermostat.", "Check the sensor circuit and the thermostat.")
        add("P0118", "Engine coolant temperature high input", "Open coolant sensor circuit, engine overheating.", "Stop if the engine is hot. Check coolant and the sensor circuit.")
        add("P0120", "Throttle position sensor circuit", "Faulty throttle sensor, wiring fault, throttle body carbon.", "Clean the throttle body and check the sensor wiring.")
        add("P0121", "Throttle position sensor range or performance", "Throttle body carbon build-up, worn throttle sensor.", "Clean the throttle body and test the sensor.")
        add("P0122", "Throttle position sensor low input", "Open or shorted throttle sensor wiring.", "Check the throttle sensor connector and wiring.")
        add("P0123", "Throttle position sensor high input", "Shorted throttle sensor signal wire.", "Check the throttle sensor connector and wiring.")
        add("P0125", "Coolant temperature too low for closed loop", "Sticking thermostat, low coolant, faulty coolant sensor.", "Check the thermostat and coolant level.")
        add("P0128", "Coolant temperature below thermostat temperature", "Thermostat stuck open, faulty coolant sensor.", "Replace the thermostat. This is the most common cause.")
        add("P0130", "Oxygen sensor circuit (Bank 1, Sensor 1)", "Faulty O2 sensor, wiring fault, exhaust leak before the sensor.", "Check the sensor wiring and for exhaust leaks.")
        add("P0131", "Oxygen sensor low voltage (Bank 1, Sensor 1)", "Lean mixture, vacuum leak, faulty O2 sensor.", "Check for vacuum leaks and the fuel pressure.")
        add("P0132", "Oxygen sensor high voltage (Bank 1, Sensor 1)", "Rich mixture, leaking injector, faulty O2 sensor.", "Check fuel pressure and injectors.")
        add("P0133", "Oxygen sensor slow response (Bank 1, Sensor 1)", "Aging O2 sensor, small vacuum leak, exhaust leak.", "Replace the sensor if the mileage is high.")
        add("P0134", "Oxygen sensor no activity (Bank 1, Sensor 1)", "Open O2 heater circuit, blown fuse, faulty sensor.", "Check the O2 heater fuse and wiring.")
        add("P0135", "Oxygen sensor heater circuit (Bank 1, Sensor 1)", "Blown fuse, open heater wire, faulty sensor.", "Check the O2 heater fuse and the sensor.")
        add("P0136", "Oxygen sensor circuit (Bank 1, Sensor 2)", "Faulty downstream O2 sensor, wiring fault, exhaust leak.", "Check the sensor wiring and exhaust.")
        add("P0141", "Oxygen sensor heater circuit (Bank 1, Sensor 2)", "Blown fuse, open heater wire, faulty sensor.", "Check the O2 heater fuse and the sensor.")
        add("P0171", "System too lean (Bank 1)", "Vacuum leak, dirty MAF sensor, weak fuel pump, clogged injectors.", "Smoke test the intake for leaks. Check fuel pressure.")
        add("P0172", "System too rich (Bank 1)", "Leaking injector, high fuel pressure, dirty MAF sensor, stuck open purge valve.", "Check fuel pressure and the EVAP purge valve.")
        add("P0174", "System too lean (Bank 2)", "Vacuum leak, dirty MAF sensor, weak fuel pump, clogged injectors.", "Smoke test the intake for leaks. Check fuel pressure.")
        add("P0175", "System too rich (Bank 2)", "Leaking injector, high fuel pressure, dirty MAF sensor.", "Check fuel pressure and the injectors.")
        add("P0201", "Injector circuit fault, cylinder 1", "Open or shorted injector wiring, faulty injector.", "Check the injector plug and wiring.")
        add("P0300", "Random or multiple cylinder misfire", "Worn plugs, weak coils, vacuum leak, low fuel pressure, low compression.", "Read the misfire counters. Check plugs and coils first.")
        add("P0301", "Cylinder 1 misfire", "Worn plug or coil, injector fault, vacuum leak, low compression.", "Swap the coil and plug to another cylinder and see if the code moves.")
        add("P0302", "Cylinder 2 misfire", "Worn plug or coil, injector fault, vacuum leak, low compression.", "Swap the coil and plug to another cylinder and see if the code moves.")
        add("P0303", "Cylinder 3 misfire", "Worn plug or coil, injector fault, vacuum leak, low compression.", "Swap the coil and plug to another cylinder and see if the code moves.")
        add("P0304", "Cylinder 4 misfire", "Worn plug or coil, injector fault, vacuum leak, low compression.", "Swap the coil and plug to another cylinder and see if the code moves.")
        add("P0305", "Cylinder 5 misfire", "Worn plug or coil, injector fault, vacuum leak, low compression.", "Swap the coil and plug to another cylinder and see if the code moves.")
        add("P0306", "Cylinder 6 misfire", "Worn plug or coil, injector fault, vacuum leak, low compression.", "Swap the coil and plug to another cylinder and see if the code moves.")
        add("P0325", "Knock sensor 1 circuit", "Open or shorted knock sensor wiring, faulty sensor.", "Check the knock sensor connector and wiring.")
        add("P0335", "Crankshaft position sensor circuit", "Faulty crank sensor, damaged reluctor ring, wiring fault.", "Check the sensor connector and wire. The engine may not start.")
        add("P0340", "Camshaft position sensor circuit", "Faulty cam sensor, stretched timing chain, wiring fault.", "Check the sensor wiring and the timing components.")
        add("P0400", "Exhaust gas recirculation flow fault", "Clogged EGR passages, faulty EGR valve.", "Clean the EGR valve and passages.")
        add("P0401", "EGR flow insufficient", "Carbon blocking the EGR passages or valve.", "Remove and clean the EGR valve. Check the passages.")
        add("P0402", "EGR flow excessive", "EGR valve stuck open, faulty vacuum control.", "Clean or replace the EGR valve.")
        add("P0420", "Catalyst efficiency below threshold (Bank 1)", "Aging catalytic converter, faulty O2 sensor, exhaust leak.", "Fix any exhaust leak or O2 fault before replacing the converter.")
        add("P0430", "Catalyst efficiency below threshold (Bank 2)", "Aging catalytic converter, faulty O2 sensor, exhaust leak.", "Fix any exhaust leak or O2 fault before replacing the converter.")
        add("P0440", "EVAP system fault", "Loose fuel cap, cracked EVAP hose, faulty purge or vent valve.", "Check the fuel cap and EVAP hoses first.")
        add("P0441", "EVAP incorrect purge flow", "Faulty purge valve, blocked or leaking hose.", "Check the purge valve and hoses.")
        add("P0442", "EVAP small leak detected", "Loose or damaged fuel cap, small crack in a hose.", "Tighten or replace the fuel cap. Check EVAP hoses.")
        add("P0443", "EVAP purge control valve circuit", "Open or shorted purge valve wiring.", "Check the purge valve plug and wiring.")
        add("P0446", "EVAP vent control circuit", "Faulty vent valve, wiring fault, blocked vent.", "Check the vent valve and its wiring.")
        add("P0455", "EVAP large leak detected", "Fuel cap loose or missing, torn hose, cracked canister.", "Tighten or replace the fuel cap. Check the EVAP hoses.")
        add("P0456", "EVAP very small leak detected", "Fuel cap seal, small hose crack, faulty vent valve.", "Replace the fuel cap first, then check hoses.")
        add("P0500", "Vehicle speed sensor circuit", "Faulty speed sensor, wiring fault, damaged tone ring.", "Check the speed sensor connector and wiring.")
        add("P0505", "Idle control system malfunction", "Carbon in the throttle body, faulty idle valve.", "Clean the throttle body and idle control valve.")
        add("P0506", "Idle speed lower than expected", "Carbon build-up in the throttle body, air intake restriction.", "Clean the throttle body. Check the air filter.")
        add("P0507", "Idle speed higher than expected", "Vacuum leak, carbon in the throttle body, PCV fault.", "Check for vacuum leaks and the PCV valve.")
        add("P0600", "Serial communication link fault", "Wiring fault between control modules, weak battery.", "Check the battery and ground connections first.")
        add("P0601", "Control module memory checksum fault", "Failed engine control module internal memory.", "Check for low battery voltage. The module may need replacement.")
        add("P0606", "Control module processor fault", "Weak battery, wiring fault, failed engine control module.", "Check the battery and grounds before replacing the module.")
        add("P0700", "Transmission control system fault", "The transmission module stored its own codes.", "Read transmission codes with a scan tool that supports them.")
        add("P0715", "Transmission input speed sensor circuit", "Faulty input speed sensor, wiring fault, dirty fluid.", "Check the sensor wiring and the transmission fluid.")
        add("P0720", "Transmission output speed sensor circuit", "Faulty output speed sensor, wiring fault.", "Check the sensor wiring and connector.")
        add("P2101", "Throttle actuator control motor circuit", "Throttle body motor fault, wiring fault, weak battery.", "Check the throttle body plug. Clean the throttle body.")
        add("P2119", "Throttle actuator control throttle range", "Throttle body carbon build-up, faulty throttle body.", "Clean the throttle body and recheck.")
        add("P2135", "Throttle position sensor voltage correlation", "Faulty throttle body sensor, wiring fault, poor connection.", "Check the throttle body connector and wiring.")
        add("P2181", "Cooling system performance", "Sticking thermostat, faulty coolant sensor, air in cooling system.", "Check the thermostat and bleed the cooling system.")
    }

    /** Loads the full offline generic code set from assets. Safe to call more than once. */
    fun initialize(context: Context) {
        if (offlineEntries.isNotEmpty()) return
        synchronized(this) {
            if (offlineEntries.isNotEmpty()) return
            val loaded = runCatching {
                val text = context.applicationContext.assets
                    .open("obdex_generic.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val array = JSONArray(text)
                val map = HashMap<String, DtcInfo>(array.length() * 2)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val code = item.optString("c").uppercase()
                    val title = item.optString("t")
                    if (code.length != 5 || title.isBlank()) continue
                    map[code] = DtcInfo(
                        code = code,
                        title = title,
                        causes = item.optString("k"),
                        action = item.optString("d"),
                        symptoms = item.optString("s")
                    )
                }
                map
            }.getOrDefault(emptyMap())
            offlineEntries = loaded
        }
    }

    fun lookup(code: String): DtcInfo {
        val key = code.uppercase()
        return builtIn[key] ?: offlineEntries[key] ?: fallback(key)
    }

    /** True when the code is in the built-in list or the offline generic set. */
    fun isKnown(code: String): Boolean {
        val key = code.uppercase()
        return builtIn.containsKey(key) || offlineEntries.containsKey(key)
    }

    fun offlineCount(): Int = builtIn.size + offlineEntries.size

    private fun fallback(code: String): DtcInfo {
        val title = when (code.firstOrNull()) {
            'P' -> "Powertrain fault code"
            'C' -> "Chassis fault code"
            'B' -> "Body fault code"
            'U' -> "Network fault code"
            else -> "Fault code"
        }
        val generic = code.length >= 2 && code[1] in '0'..'2' && code.startsWith("P") ||
            code.startsWith("B0") || code.startsWith("C0") || code.startsWith("U0")
        val causes = if (generic) {
            "A general powertrain or body fault. This code is not in the offline list."
        } else {
            "A manufacturer-specific code. The exact meaning depends on the car make and model."
        }
        return DtcInfo(
            code = code,
            title = title,
            causes = causes,
            action = "Use Web search or the car maker's service data to look up this code.",
            symptoms = ""
        )
    }
}
