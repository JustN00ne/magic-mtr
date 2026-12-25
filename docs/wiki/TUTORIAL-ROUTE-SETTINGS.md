# Tutorial: route settings (timetable and headcode class)

**What it does:** gives a route its own timetable. You say when the train leaves each stop, counted from the moment
it leaves its depot, and MAGIC turns that into the dwell time at each stop. You can also give the route a minimum dwell
time and a headcode class, which decides which trains overtake which.

This takes about 3 minutes. Follow the steps in order.

---

## Before you start

1. **The route has its stops.** Add the route's platforms in the Dashboard first: the settings list the route's stops
   in order.
2. **A depot runs the route.** The times count from the train's departure from its depot, so the route must be in a
   depot's list of routes.
3. **On a server, you can edit routes.** The settings are saved on the server and sent to every player.

---

## Step 1: open the route settings

1. Open the MTR **Dashboard**.
2. Click the **Routes** tab at the top.
3. Find your route and click its **edit** button: MTR's route screen opens (name, colour, route type).
4. Click **Timetable**, below the route type and the checkboxes on the left.

The **Route settings** screen opens, with the route's name in its title.

---

## Step 2: set when the train leaves each stop (optional)

The lower part of the screen lists the route's stops in order:

- **Stop**: the stop's number, the station and, in brackets, the platform (*Entroncamento (2)* is platform 2).
- **Departs +**: when the train leaves that stop, counted from its departure from the depot.

Type the times as **H:MM:SS**, for example:

| Stop | Departs + | Meaning |
|---|---|---|
| 1. Entroncamento (2) | `0:02:00` | leaves 2 minutes after leaving the depot |
| 2. Defeza (1) | `0:08:30` | leaves 8 minutes 30 seconds after leaving the depot |
| 3. Santa Vitória (3) | *(blank)* | keeps the platform's own dwell time |

Good to know:

- **Leave a stop blank** to keep its platform's dwell time. You do not have to time every stop.
- Shorter forms work too: `8:30` is 8 minutes 30 seconds, `90` is 90 seconds. A leading `+` is ignored.
- Times must **go up** from stop to stop (a stop cannot leave before the one before it), and stay within 48 hours.
- The times are **real time**, also for depots that run on Minecraft time.
- Routes with many stops have several pages: use **<** and **>** at the bottom (*Page 1/3*).

MAGIC turns the times into the dwell time at each stop, so MTR's own timetable, the arrival boards (PIDS) and the
delays all match them.

---

## Step 3: set a minimum dwell time (optional)

**Minimum dwell time** is for the whole route: no stop is ever shorter than this, for example `0:00:30` for 30
seconds (at most 1 hour).

It matters for **late trains**: a train that arrives too late to leave on time does not leave at once, it still stops
for the minimum dwell time. This also covers late trains that MTR would shorten stops for (the siding's
"reduce dwell time" option). Leave it blank for no minimum.

---

## Step 4: choose a headcode class (optional)

Click the **Headcode class** button until it shows the class you want. It goes round
`none` → `9` → `1` → `2` → `3` → `none`:

| Class | For |
|---|---|
| 9 | high speed |
| 1 | semi-fast |
| 2 | stopping / suburban |
| 3 | trains leaving the depot |
| none | never overtakes and is never overtaken |

The class is only used for **overtaking at stations with alternative platforms** (see
[TUTORIAL-ALTERNATIVE-PLATFORMS.md](TUTORIAL-ALTERNATIVE-PLATFORMS.md)). Trains overtake in this order:

**9 late > 9 > 1 late > 1 > 2 late > 2 > 3 late > 3** (late = at least 1 minute behind time).

When a train of a higher class would catch up with a slower one after a station, the slower train is sent to a free
alternative platform and waits there with its doors open until the faster train has passed (at most 5 minutes). On its
way from the depot to its first stop, a train runs as class 3.

---

## Step 5: save

The green text at the bottom says what will be saved, for example *"2 timed stops, class 1"*. If it is **red**,
something is wrong (see the checklist below) and **Save** cannot be clicked.

- **Save**: saves the settings on the server and generates every depot that runs the route again, so the new times
  count from the next departures.
- **Cancel**: closes the screen without saving.
- **Remove**: deletes all of the route's settings (times, minimum dwell time and class). The route uses its platforms'
  dwell times again.

---

## Good to know

- A time belongs to its stop's **platform**: adding or removing other stops does not move it. If you change a stop to
  another platform, set its time again.
- Trains that arrive **early** only wait for their departure time if the siding's "early trains increase dwell time"
  option is on, as in MTR.
- The settings are stored in `config/MAGIC/configs/route_timetables.json` on the server.

---

## It doesn't work: checklist

| What you see | Why | Fix |
|---|---|---|
| No **Timetable** button | You are in the Dashboard's route list, not the route's own screen | Open the route's screen (step 1) |
| *"This route has no stops yet."* | The route has no platforms | Add the route's stops in the Dashboard |
| *"... is not a time (use H:MM:SS)"* | A letter or a wrong character in a time | Use digits and `:` only, eg `0:05:00` |
| *"Minutes and seconds must be below 60"* | eg `0:75:00` | Write `1:15:00` |
| *"Stop 3 departs before or with stop 2"* | The times do not go up | Make each time later than the stop before it |
| *"The minimum dwell time must be at most 1 hour"* | Minimum dwell time too long | Use a shorter time |
| Trains still keep the old times | The depot has not run new trains yet | Wait for the next departures from the depot |
| Trains never overtake | The route has no class, or the station has no alternative platforms | Step 4, and set up alternative platforms |
