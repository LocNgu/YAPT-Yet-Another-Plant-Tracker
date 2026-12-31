# Product ADR-0094: A trip can have nobody watering, and then gets a before-and-after plan

**Status**: accepted

**Date**: 2026-12-29

**Amends**: [ADR-0065](0065-away-mode.md) (trip setup, the sitter flow, the Care banner) and
[ADR-0076](0076-away-mode-lines-up-waterings-around-a-trip.md) (what is listed before leaving).

## Context

Issue #1079. Away mode assumed a plant sitter. For many trips nobody comes by, and the owner only wants to know what
to water before leaving and what will need water on return. With no sitter, Before you leave planned up to a visit
that would never happen: a plant coming due later in a long trip was counted as "can wait", and on a short trip a
plant due after the return was listed under Check the soil.

Alternatives rejected: reading "no rhythm saved" as "nobody" (it already means "not chosen yet"); logging from the
return list, and a welcome-back banner (Home already lists overdue plants, and its watering flow keeps the per-plant
questions).

## Decision

- Each trip says who waters: **A sitter** or **Nobody**. It can be changed at any time, including while away. A new
  trip takes the choice of the stored trip created last, else Nobody. Trips from before this decision are sitter
  trips. A sitter trip behaves as before.
- Switching to Nobody deletes still-planned visits from today on and says how many, without a confirmation. Older,
  confirmed and not-held visits are records and stay, with their Confirm actions. The saved rhythm is kept.
- A Nobody trip has no rhythm step, visit planning or sitter wording. It has a **Trip plan**, available from the
  moment the trip is saved.
- Before the trip, everything is evaluated as of `L`, the last day at home (`E` is the trip's last day). Each plant is
  in at most one group, in this order: **Hold for your last day** (product ADR-0076's rule, only before `L`);
  **Water** (due by `L`); **Check the soil** (due after `L` and before `E`, at least 70% through the interval, with no
  requirement that the interval lasts the whole trip); **May run dry** (`E - L` at least 1.5x the usual interval).
  A May run dry plant already in another group stays there, tagged.
- Only on `L` can plants be ticked and logged, through `QuickLogUseCase.bulkLog`. Before `L` the plan is a read-only
  preview. A plant watered today, or rescheduled today (product ADR-0083), is not offered for watering.
- **When you're back** lists what is due by `E`, longest overdue first. Until the trip starts it assumes that what is
  due by `L` gets watered then; from the first trip day it uses real logs only. A plant
  rescheduled today on `L` is not assumed watered and keeps its real due date.

## Consequences

- A recently watered plant is never suggested again to stretch it: a pot cannot store extra water. It is only shown
  under May run dry.
- The invariants of product ADR-0065 and product ADR-0076 stay: no plant-row write, due dates only from
  `TodayQueueAggregator`, logs only through `QuickLogUseCase`, and suggestions never move a due date.
- DB version 24 and backup schema 27 add the choice to a trip; older data reads as a sitter trip.
- Trips where a sitter covers only some plants, and tips for making plants last longer, remain out of scope.
