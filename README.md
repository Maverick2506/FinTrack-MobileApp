# FinTrack (Android)

Native Android personal finance manager built with **Kotlin**, **Jetpack Compose**, and **Material 3** — ported from the FinTrack React + Vite web frontend.

## Features

- **Overview Dashboard**: Month switcher, Safe to Spend cash-flow tile, Net Worth & Checking statement sync, Total Savings, Active Debt, Card Balances, Monthly Summary, Upcoming Bills with 1-tap Mark Paid, Category Budgets progress bars, and an interactive 60-day Cash Flow forecast chart.
- **Quick Add**: Natural-language transaction entry (e.g., `23.40 lunch visa`, `120 hydro due fri`, `+2100 paycheque`) with live parsed preview, custom category rules, and recent entry chips.
- **Transaction Ledger**: Real-time search, type & category filter chips, collapsible Upcoming section, day-grouped entries with daily net totals, edit modal, and soft delete with Undo & Trash restoration.
- **Analytics**: Category spending donut chart, editable monthly category budgets, 6-month Income vs Spending bar chart, and Net Worth breakdown.
- **Debt Management**: Active debt tracking, statement sync, payment recording, and an interactive **Avalanche vs. Snowball Payoff Planner** with extra monthly payment simulation and dual-curve balance chart.
- **Savings Goals**: Goal progress bars, TFSA / RRSP / FHSA contribution room tracking, and monthly / per-paycheque pacing status.
- **Credit Cards**: Card balance, credit limit, utilization gauge, statement sync, and payment recording.
- **Subscriptions, Rules & Trash**: Normalized monthly/annual recurring costs, Quick Add auto-categorization rules, and 30-day Trash restoration.

## Architecture

- **UI**: Jetpack Compose + Material 3 (`Outfit` & `JetBrains Mono` bundled fonts)
- **Navigation**: Type-safe Navigation Compose with adaptive `NavigationBar` / `NavigationRail`
- **State & Storage**: MVVM (`ViewModel` + `StateFlow`) with on-device JSON persistence (`FinTrackRepository`)
