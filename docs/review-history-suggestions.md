# Design notes: suggesting scheduler settings from review history

Roadmap item D (originally item 5). The decisions still needed are in [ROADMAP.md](ROADMAP.md#d-suggest-scheduler-settings-from-review-history). These are design notes only, nothing here is built yet. They build on the scheduler fix and the suggestions from the memorized amount (`SchedulerSuggestions`), which are on the same branch.

## What the history can tell us

Everything below comes from data the app already keeps: `review_events` (date, rating, type) and each page's progress. Nothing new has to be recorded.

| Signal | How it's measured over the last 4 weeks | What it suggests |
|---|---|---|
| **Typical daily load** | Median number of long-term reviews (scheduled and Extra) on days with any review | Whether the daily goal matches what the user actually does |
| **Slipping** | Share of long-term reviews that came more than `rotationDays` after the page's previous review | The user can't keep up with the cycle |
| **Missed days** | Days with no reviews | Context for the slipping signal: slipping from missed days needs no settings change |
| **Long-term ratings** | Share of long-term reviews rated Strong, and rated Weak or Failed | Whether the cycle is too long or too short for this user |
| **Doing more than asked** | Days where long-term reviews exceeded the target (logged extra reviews) | The user could handle a higher goal and a shorter cycle |

Only long-term reviews count for the ratings and slipping signals. New and recovery reviews are on their own schedules.

## Rules

Each rule produces at most one change. Rules are checked in this order, and the first that applies wins, so a suggestion never pulls in two directions.

1. **Can't keep up.** At least 20% of long-term reviews slipped past the cycle, *and* on most days with reviews the user stopped before the daily target (typical daily load below the target), *and* the user missed fewer than 1 day in 4. Suggest a longer cycle that matches the typical daily load: `ceil(memorized / typical load)`, rounded up to a whole number of days and capped at 60. Reason shown: "On a typical day you review about 28 pages, so a 22-day cycle fits better than 15."
   - If the user missed 1 day in 4 or more, the slipping comes from missed days, not the settings. Suggest nothing. The weekly summary already shows missed days.
2. **Struggling.** At least 15% of long-term reviews rated Weak or Failed. Suggest a cycle about 20% shorter, but only if the daily target that cycle needs stays under the 41-page cap. Otherwise suggest nothing: a shorter cycle would mean more pages a day than the app recommends. Reason: "About 1 in 5 long-term pages came back Weak or Failed, so reviewing them more often should help."
3. **Very solid.** At least 90% of long-term reviews rated Strong and at most 3% Weak or Failed. Suggest a cycle about 25% longer (at least 2 days more), capped at 30 days. Reason: "Almost every long-term page came back Strong, so you can review each one less often."
4. **Doing more.** On most days the user reviewed at least 25% more long-term pages than the target, without slipping. Suggest a daily goal equal to their typical load, and the matching shorter cycle. Reason: "You've been reviewing about 50 pages a day. Set that as your goal?"

"Most days" means at least 60% of days with reviews. The thresholds are first guesses, to be checked against the simulation (see Testing).

## Enough history first

- At least 28 days since the first review, at least 20 days with reviews in the last 4 weeks, and at least 100 long-term reviews in the last 4 weeks. Below that the percentages are noise for a small hifz.
- At least 4 weeks since the scheduler settings were last changed, by hand or by accepting a suggestion. Earlier history describes the old settings.

## How it combines with the suggestions from the memorized amount

This was the roadmap's open question. Proposal: **one suggestion card, with one set of values and up to two reasons.**

- The memorized amount gives the baseline (`SchedulerSizing.recommended`). History adjusts it with the rules above.
- When the memorized pages changed significantly, the card shows the adjusted values with both reasons: "You've memorized 2 more juz since these were set. Almost every long-term page came back Strong, so a 20-day cycle should be enough."
- When only history applies (checked at the monthly check), the card shows the history reason alone.
- After the user accepts history-based values, the next memorized-amount suggestion keeps the history adjustment instead of resetting to the baseline. Store the adjustment as a ratio (`rotationAdjustment`, for example 1.25) next to the scheduler settings. The baseline is then scaled by it, until the history rules say otherwise.
- A dismissal covers the combined values, as now: the same values aren't suggested again until the memorized pages change significantly or 4 more weeks of history give different values.
- Hand-set values are respected: once a user changes the cycle by hand, history suggestions wait 4 weeks (see above) and then compare against the hand-set values, not the baseline.

## Where it shows

The same places and the same card as today's suggestions: the dashboard and the top of the scheduler settings, with "Use these" and "Not now". Settings could also show a quiet line under the review cycle describing what the history shows, even when nothing is suggested ("Last 4 weeks: 92% Strong, 2% Weak or Failed"). That lets users see why no change is suggested.

## Implementation sketch

- `ReviewHistoryStats` in `core-domain`: a pure function from events, progress and settings to the signals in the table. It is computed once per monthly check and when the suggestion card is shown, not on every dashboard update.
- `SchedulerSuggestions.suggestion` gains a `history: ReviewHistoryStats?` parameter, so all the rules live in one place, with the same tests style as `SchedulerSuggestionsTest`.
- New setting `rotationAdjustment: Double = 1.0`, applied in `withRecommendedScheduler` and the suggestion baseline.

## Testing

- Unit tests for each rule and each threshold, plus the "first rule wins" ordering and the history minimums.
- Extend the scheduler simulation so its simulated user applies accepted suggestions every 4 weeks, and run it on the mixed-rating 15- and 30-juz scenarios. Those currently run at the daily maximum with 76–83% of reviews past the cycle, which is rule 1's case. The rules should bring that close to 0% without suggesting changes in the mostly-Strong scenarios, which already stay inside the cycle.

## Open questions

- Thresholds: are 20% slipping, 15% Weak or Failed and 90% Strong the right lines? The simulation can show how often each one fires, but not what feels right to a hafiz.
- Rule 3 ("very solid") suggests a longer cycle, which means fewer pages a day for someone who is keeping up. That goes against the answer below. Drop rule 3, or keep it?
- If rule 3 stays: should it be allowed to go past 30 days for a small hifz, where the cycle is short to begin with?

## Answered

- **Lowering the daily goal** (2026-12-11): the app is there to encourage more revision, so suggestions never lower the goal for any other reason. The only exception is rule 1: when the user regularly falls short of the goal and isn't just missing days, a goal they can actually meet (with the longer cycle that goes with it) is better for motivation than never being on track. Rules 2 and 4 only ever raise it.
