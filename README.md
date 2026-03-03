# 💧 Hydro

A biological hydration tracker for Android that simulates real human water metabolism.

## Features

- **Leaky Bucket Model** - Water constantly drains based on your body weight and time of day
- **Bio-Rhythm System** - Drain rate changes throughout the day:
  - 🌅 Early Day (0.8x) - Slow start after waking
  - ☀️ Peak Active (1.5x) - Highest drain during midday
  - 🌤️ Evening (1.0x) - Normal sustained drain
  - 🌙 Sleep (0.25x) - Minimal drain while sleeping
- **Smart Notifications** - Alerts only when your hydration hits zero (not during sleep)
- **Streak Tracking** - Keep your dehydration under 60 min/day to maintain streaks
- **Visual Mascot** - Cute character shows your hydration status at a glance

## How It Works

Unlike traditional apps that remind you every hour, Hydro calculates your actual hydration balance:

- **Inflow:** Log water when you drink
- **Outflow:** Continuous drain based on weight × time-of-day multiplier
- **Balance:** Stay above 0ml to keep your mascot happy!

### Drain Rate Formula

- base_rate = weight_kg × 0.03 ml/min
- effective_rate = base_rate × sensitivity × time_bracket_multiplier

## Installation

Download the latest APK from the [Releases](https://github.com/Arpanmondalz/Hydro/releases) page.

## Building from Source

1. Clone the repository
2. Open in Android Studio
3. Build → Generate Signed APK

## License

MIT License - Feel free to use and modify!
