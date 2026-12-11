# LiftLog

A simple, offline Android workout tracker – a lightweight Hevy without the paywall and without the extras.

> **Specification: [SPEC.md](SPEC.md) · Design: [DESIGN.md](DESIGN.md) · Agent/developer guide: [CLAUDE.md](CLAUDE.md).** This file is the short project pitch. Where it differs from SPEC.md, SPEC.md wins.

## What problem am I solving?

I want to log my gym workouts (exercises, sets, weight and reps) for free, offline, without ads, accounts or paywalled features.

## Who are my users?

People who lift weights and want to write down what they did in the gym – first of all me. One user per phone, no accounts.

## How do I want to solve it? (MVP)

A small Android app with three tabs:

- **Workout** – the home screen: "Welcome back", how many workouts I did in the last 7 days, my recent PRs and my last 3 workouts. From here I start a workout, add exercises, log sets (weight in kg × reps, checkbox when done), finish or discard it. The workout is saved continuously and gets an automatic name from the time of day (Morning / Afternoon / Evening / Night workout), which can be renamed. Each set shows what I did **last time** on that exercise. A 🏆 badge appears when a set beats my **heaviest weight** on that exercise.
- **History** – list of finished workouts, detail of each one, delete a workout.
- **Exercises** – my own exercise list: create, rename, delete. Only **Bench Press** comes preinstalled; I create everything else.

To try the app without weeks of logging, an empty app offers **Load demo data**: 23 sample workouts modelled on my own upper/lower split from my Hevy export.

## What will NOT be in the MVP (non-goals) and why

| Non-goal | Why |
|---|---|
| Statistics and charts | A big feature on its own; the MVP is about logging. The home screen only shows a short summary. |
| Gyms, GPS, per-gym PRs | Adds a whole entity, permissions and location logic for little value in a first version. |
| RPE / RIR, set types (warm-up, backoff), unilateral sets | Weight × reps is enough to track training. Every extra field complicates the UI and the PR rule. |
| Routines / templates / repeat workout | Not needed to log a workout; can come later. |
| Rest timer | Needs a foreground service and notifications. |
| Editing finished workouts | Delete and log again is good enough for v1. |
| Exercise library with images or instructions | Content work; the user names their own exercises. |
| Accounts, backend, sync, export | Offline-only keeps the app simple and free. |
| Theme switch, kg/lb switch, iOS, tablets, landscape | Not needed for a "good enough" first version. |

## What technologies do I need?

Kotlin, Jetpack Compose + Material 3, Room (SQLite), Hilt, Navigation Compose, Coroutines/Flow, Gradle Kotlin DSL, JUnit, GitHub Actions. Android only: **minSdk 26, targetSdk 36, compileSdk 36**, JDK 17. Package `app.liftlog`. No backend.
