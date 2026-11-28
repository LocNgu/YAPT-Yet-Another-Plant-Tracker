# Product ADR-0090: Plant Detail shows the basics first; rarer settings sit in a collapsed section with a summary

**Status**: accepted

**Date**: 2026-11-28

## Context

The Water tab's interval card carried the interval, the seasonal hint, the confidence row, the seasonal strength / Pin control, the dormancy window and cadence, the seasonal curve chart and the "Why this date?" button. Most plants never change the strength, dormancy or curve, yet they dominated the card (#1038). The Add Plant wizard already hides the same settings under a collapsed "More options" section (product ADR-0086). The alternative of keeping everything in the card, or removing the settings from Plant Detail, was rejected: owners adjust them here after the plant exists.

The card also offered the explanation sheet twice in a row: a "Why?" link on the confidence row and the full-width "Why this date?" button right below it.

## Decision

On Plant Detail, the main card shows the basics first: the enable switch and interval slider, the seasonal hint and the confidence row, whose ">" opens the explanation sheet (an explanation, not a setting). Seasonal strength / Pin, the dormancy window and cadence, and the seasonal curve move into a **More options** section at the bottom of the same card, below a divider, reusing the wizard's header and Expanded/Collapsed wording. The section belongs to the card it configures rather than floating between the card and the insights. Applied first to the Water tab; Edit Plant, Fertilize and Repot follow as separate PRs (#1042 to #1044).

Differences from product ADR-0086:
- The section **never auto-expands** on a non-default value. Instead the header shows a one-line summary of every non-default value, joined with " · " (for example "Dormant Nov–Feb · Custom strength"), so a configured value is never hidden. With everything at default the header is the title alone. The summary wraps and is never truncated.
- The expanded state is `rememberSaveable` and keyed on the selected tab: it survives rotation, is not stored per plant or in DataStore, and starts collapsed each time the tab opens.
- The header is one merged clickable element with an Expanded/Collapsed `stateDescription`; the summary is part of its announcement.

The card has **one** way into the explanation sheet, and it carries no text: the confidence row ends in a ">" and the whole row opens the sheet. Both the "Why?" link and the full-width "Why this date?" button are gone. The Water tab shows no date, so "this date" pointed at nothing on screen, and a text label next to the confidence caption read as clutter. The sheet is titled "Schedule details", and every entry point (the row, the hero line, the seasonal hint) uses the click label "Open schedule details" for TalkBack. A plant with no confidence row yet (never adapted, or a dormant-only schedule) has no entry point inside the card; the hero line and the seasonal hint still open the sheet. Keeping a text link just for that case was rejected, because the row appears after the first waterings the app learns from.

The seasonal strength and dormancy settings show their `InfoTooltip` (product ADR-0087) here. Visibility rules are unchanged: strength and the curve need the watering schedule on, dormancy shows either way, so More options renders with the schedule off too. This is presentation only; no stored value or schedule logic changes.

## Consequences

- A plant with unusual settings shows its summary under the header instead of the controls; changing one takes an extra tap.
- Expanding More options grows the card itself; the insights card and history stay below it.
- Later surfaces (#1042 to #1044) follow the same basics-first rule and summary header, inside the card they configure.
- #1006 restyles the card and must keep More options as its last section.
- Older ADRs and docs still say "Why this date?" for the sheet; they mean the same sheet.
