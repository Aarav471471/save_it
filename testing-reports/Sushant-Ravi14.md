# save_it Testing Report

- **GitHub username:** Sushant-Ravi14
- **Device:** Vivo T4 Ultra (physical Android device)
- **Android version:** Android 16 (OriginOS 6)

## Features explored and results

| Feature | Result (Pass/Fail) | Observations |
|---|---|---|
| Build and launch (`./gradlew assembleDebug`) | Pass | Built cleanly and installed on my Vivo T4 Ultra. Onboarding flow (currency `INR`, account creation `Sushant Ravi`, spending caps) worked smoothly. |
| Add expense: ₹120 `Coffee`, Food | Pass | Added via the Add Transaction sheet with the Food category on `18 Dec 2026`. Appeared under Today as `-120 INR`. |
| Add expense: ₹250 `Sushant-Ravi14` | Pass | Added `Sushant-Ravi14` (`-250 INR`) and immediately reflected in the Today list and Home summary total (`370 INR` spent vs `INR 200` daily cap). |
| Add income: ₹5,000 | Pass | Added `Freelance` (`+5000 INR`) using the Income toggle; displayed with a green badge under Today. |
| Transaction history & calendar view | Pass | Opened Transactions via the top-right Search icon; verified List search/filters and Calendar view showing `18 Dec 2026` marked with a transaction dot. |
| Analytics screen | Fail | Bottom navigation bar is commented out/not shown on Home, so the Analytics screen could not be opened from the UI. |
| Light and Dark mode | Pass | Switched between Light and Dark modes in Settings; UI updated cleanly across Home and Settings. |
| Delete confirmation dialog (Cancel & Delete) | Pass | Triggered `Delete Transaction` dialog (`Delete "Sushant-Ravi14"? This cannot be undone.`). Tested both `Cancel` (kept item) and `Delete` (removed item). |

## Bugs encountered

No crashes encountered. Minor observations:
1. The bottom navigation bar is disabled/hidden in the current build, leaving no navigation path from Home to the Analytics (or Friends) screen, even though the Transactions screen is reachable via the Search icon.
2. `SummaryCard` on Home shows total expenses (`370 INR`) and caps at `100%` of the `200 INR` daily limit without displaying net balance or clearly separating the `+5000 INR` income entry.

## Questions

**1. Which feature did you find most useful and why?**

The quick-entry bar and the Home summary card with the daily spending cap progress bar—it makes logging daily expenses fast and immediately shows how close you are to your daily limit.

**2. What is one improvement you would suggest?**

The Splash screen of the app could be better. While opening the app the logo of the app should pop up with a subtle and smooth animation, this can significantly enhance the user experience and make the app look more premium and professional.

**3. Did you encounter any unexpected behaviour while using the application?**

Entering `5000 INR` income (`Freelance`) did not offset the `370 INR` figure on the Home card, and Analytics wasn't reachable from Home because the bottom navigation bar wasn't visible.

## Screenshots

| Home (Dark Mode) | Add Transaction (`Coffee`) | Transactions & Calendar View |
|---|---|---|
| ![Home Dark](assets/Sushant-Ravi14/Home%20(Dark%20Mode).jpg) | ![Add Transaction](assets/Sushant-Ravi14/Add%20Transaction%20(Coffee).jpg) | ![Calendar View](assets/Sushant-Ravi14/Date%20Picker.jpg) |

| Home (Light Mode) | Settings (Dark Mode) | Delete Confirmation Dialog |
|---|---|---|
| ![Home Light](assets/Sushant-Ravi14/Home%20(Light%20Mode).jpg) | ![Settings Dark](assets/Sushant-Ravi14/Settings%20(Dark%20Mode).jpg) | ![Delete Dialog](assets/Sushant-Ravi14/Delete%20Confirmation%20Dialog.jpg) |
