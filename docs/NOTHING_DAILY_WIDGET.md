# Nothing Daily — Native Android All-in-One Widget Specification

**Widget Name:** `Nothing Daily` (`WidgetKind.NOTHING_DAILY` / `NothingDailyWidget`)  
**Target Hardware:** Nothing Phone (2a) — 6.7" AMOLED (1084 × 2412 px, 120 Hz, Android 17)

## 1. Core Functionalities (Strict 5-Only Telemetry)
1. **Digital Clock** (Dot Matrix / Sans / Tech Mono, 12h/24h auto/manual, optional AM/PM shoulder indicator).
2. **Date & Day** (`SUN, 20 DEC`, aligned cleanly flush-left below the clock, zero location clutter).
3. **Weather** (Original monochrome weather icon, current temperature `°C`/`°F`, condition, `H:` / `L:`, dynamic city name strictly inside weather quadrant).
4. **Air Quality Index (AQI)** (Real Open-Meteo `PM2.5` / `PM10` / `NO2` / `O3` & `us_aqi`, selectable CPCB **India AQI** or **US AQI**, segmented semicircular dot-matrix gauge, text severity category + non-color severity glyph, `#D71921` warning state when Poor/Unhealthy+).
5. **Daily Steps** (Native hardware `TYPE_STEP_COUNTER`, original circular dot-matrix ring + percentage + goal completion beacon in `#D71921`).

## 2. Adaptive Responsive Layouts
| Size | Grid Target | Composition |
|---|---|---|
| **2×1 Mini** | `168 × 80 dp` | 2-row micro-grid: compact clock+date top-left, temp+city top-right, segmented AQI & steps bars bottom. |
| **2×2 Square** | `168 × 168 dp` | 4 balanced square quadrants: clock+date, weather+city, 11-dot semicircle AQI gauge, and 16-dot circular steps ring. |
| **4×1 Wide Strip** | `344 × 82 dp` | 4-column horizontal deck: Clock/Date \| Weather \| AQI bar \| Steps bar. |
| **4×2 Compact** | `344 × 168 dp` | Top-left compact clock + date; Top-right compact weather; Bottom-left horizontal segmented AQI dot bar; Bottom-right horizontal segmented steps dot bar. |
| **4×3 Balanced Default** | `344 × 256 dp` | Hero dot-matrix clock + date; Right-aligned weather + monochrome icon; Equal-weight bottom quadrants with 180° semicircular AQI dot gauge & circular steps dot ring. |
| **4×4 Expanded** | `344 × 344 dp` | Oversized 60 sp clock, spacious typography & padding, large semicircular AQI gauge & circular steps dot ring (same 5 core functionalities, zero feature bloat). |

## 3. Themes & Tokens
- **AMOLED Black**: `#000000` bg · `#FFFFFF` primary · `#8E8E93` dim · `#242426` inactive dots · `#D71921` Nothing Red.
- **Dark Gray**: `#161618` bg · `#FFFFFF` primary · `#98989F` dim · `#2E2E32` inactive dots.
- **Pure White**: `#FFFFFF` bg · `#0A0A0C` primary · `#636366` dim · `#DCDCE0` inactive dots.
- **Transparent**: Smoked scrim scaled by user opacity (`15%–100%`) with crisp outer contrast stroke (`0x52FFFFFF` / `0x48000000`).
- **System Adaptive**: Material You system neutral surfaces with `#D71921` alert indicator.

## 4. Independent Touch Targets
| Quadrant Zone | Action |
|---|---|
| `daily:clock` | Launches Android System Clock (`AlarmClock.ACTION_SHOW_ALARMS`) |
| `daily:date` | Launches Android System Calendar (`CalendarContract.CONTENT_URI`) |
| `daily:weather` | Opens Nothing Island `DailyWeatherDetailScreen` |
| `daily:aqi` | Opens Nothing Island `DailyAqiDetailScreen` |
| `daily:steps` | Opens `Fitness` tab inside Nothing Island |

## Weather source

Tap the weather area, choose **Set up sync**, then select **Nothing Weather sync** in Android Accessibility.
This optional service works independently of the island overlay. When Nothing Weather displays the same
city as the widget, its current temperature, high, low and condition take priority for up to one hour.
The weather details card shows the source and the time the reading was seen. Open Nothing Weather again
to update that reading. The refresh arrow updates the Open-Meteo data.

The reading stays in memory. Turning off the service or restarting the app process clears it.
Open-Meteo supplies the fallback, forecast and air quality. A different city, an incomplete header or
changed view IDs cannot replace the current reading with values from another location.
