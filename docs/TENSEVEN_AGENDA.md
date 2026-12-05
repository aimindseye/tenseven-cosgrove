# TenSeven agenda contract

How TenSeven Calendar and TenSeven Tasks share the owner's Personal and Work items with Cosgrove, so that "how does my
evening look?" covers both. Cosgrove already reads this contract (`core/TenSevenAgenda.kt`,
`platform/PhoneLookup.kt`). Until an app serves it, Cosgrove finds nothing and answers from the phone's calendars.

## Who talks to whom

```
Work profile                         Personal profile
TenSeven Calendar (Work copy)  --->  TenSeven Calendar (Personal copy)  --->  Cosgrove
TenSeven Tasks    (Work copy)  --->  TenSeven Tasks    (Personal copy)  --->  Cosgrove
         connected-apps link (TenSeven Spaces)         content provider below
```

1. TenSeven Spaces lists each Work app in `DevicePolicyManager.setCrossProfilePackages` ("Work apps connected to
   personal", on by default).
2. TenSeven Calendar and Tasks declare `android.permission.INTERACT_ACROSS_PROFILES`, and the owner allows "Connected
   work & personal apps" for each once (Settings, or `CrossProfileApps.createRequestInteractAcrossProfilesIntent()`).
3. The Personal copy asks its Work copy for items in the window (for example by binding a service in the Work profile
   with `CrossProfileApps.bindServiceAsUser`) and merges them with its own, marking each with its space.
4. The Personal copy serves the merged list through the provider below. Cosgrove never talks to the Work profile.

## Permission

```xml
<permission
    android:name="io.github.aimindseye.tenseven.permission.READ_AGENDA"
    android:protectionLevel="signature" />
```

Each provider sets it as `android:readPermission` and exports nothing writable. Every TenSeven app that serves or reads
the contract declares the permission (so it exists whichever app is installed first) and must be signed with the same
TenSeven release key.

## Calendar: events

`content://io.github.aimindseye.tenseven.calendar.agenda/events?from=<ms>&to=<ms>`

Every event (Personal and Work) that overlaps the window, epoch milliseconds, `from` included, `to` not.

| Column | Type | Meaning |
| --- | --- | --- |
| `title` | TEXT | Event title |
| `begin` | INTEGER | Start, epoch ms |
| `end` | INTEGER | End, epoch ms |
| `all_day` | INTEGER | 1 for an all-day event |
| `space` | TEXT | `personal` or `work` |

If TenSeven Calendar also shows the phone's own calendars, it may return those events too: Cosgrove shows an event that
both list (same title and start) once, as TenSeven has it.

## Tasks: tasks due

`content://io.github.aimindseye.tenseven.tasks.agenda/tasks?from=<ms>&to=<ms>`

Open (not done) tasks, Personal and Work, due in the window. A task with a date but no time is due at the start of
that day.

| Column | Type | Meaning |
| --- | --- | --- |
| `title` | TEXT | Task title |
| `due` | INTEGER | Due time, epoch ms |
| `has_time` | INTEGER | 0 when the task has a date only |
| `space` | TEXT | `personal` or `work` |

## How Cosgrove shows them

All-day events and date-only tasks appear only when the whole day is asked for ("what's on tomorrow"). Items are in
time order, at most 12. Work items end with "(Work)"; tasks start with ☐. No item is stored or sent to the model.

## Not covered yet

TenSeven Notes (no question uses them yet) and notifications from Work apps.
