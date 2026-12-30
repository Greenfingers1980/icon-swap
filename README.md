# Icon Swap

A small Android app by J Lewis Software for giving any app your own home-screen icon.

1. Pick an app from the list.
2. Choose your picture, then a style:
   - **Replace**: your picture becomes the icon.
   - **Overlay**: your picture sits on top of the app's own icon, with a see-through slider.
   - **Badge**: your picture is the icon, with the original tucked small in the corner.
3. Pick a shape, size and background colour, then tap **Add to home screen**.

Your icon goes on the home screen as a tiny widget: full size, no badge, and you can
long-press it to stretch it bigger. It opens the real app, so you can remove the old icon.
**Add as a shortcut instead** makes a normal-looking icon, but some phones badge those.

## Install

Each push to `main` builds the app on GitHub. Open the **Releases** page on your phone,
tap `IconSwap.apk`, and allow your browser to install apps when Android asks.

If your home screen won't place the icon directly, long-press an empty space →
Widgets → Icon Swap, and drag it on: the icon you just made appears.

## J Lewis Home (launcher)

The same install includes **J Lewis Home**, a simple home screen with no ads or tracking:
your own wallpaper, a clock, a home grid, a bottom row of up to 5 apps, and an All apps list.

- Turn it on: Settings → Apps → Default apps → Home app → **J Lewis Home**.
- Swipe up or tap **All apps**. Press and hold an app to add it to the home screen or the bottom row.
- **Drag and drop:** press, hold and drag to rearrange, move between the home screen and bottom row,
  drag out of All apps, or drop on the bar at the top to remove. Press and hold without moving
  for **Change icon**, **Rename** and App info.
- Custom icons show full size everywhere, with no badge.
- To go back to your old home screen, choose it again in the same Settings menu.

### ADHD home (5.0)

The first page is now the clock and **six anchors**: your six daily apps, each with its own colour
and its own shape (red circle, green square, purple triangle, orange hexagon, teal diamond, rose shield),
widely spaced and fixed in place. It is designed from research on ADHD and visual search: one obvious
difference per app instead of a grid of look-alikes. Starting set: Calendar, Spotify, Gemini, Claude, Maps,
JW Library. The bottom row holds the talk-and-pay apps: Phone, WhatsApp, Gmail, Google Wallet.

- Tap an anchor to open it. Press and hold for **Swap for another app** or **Take off home**.
  The colour and shape belong to the place, so a swapped-in app takes that place's colour and shape.
- An empty place shows a dashed outline: tap it to choose an app.
- The apps that were on your first page move to the next page; nothing is removed.
- Turn it off or on: press and hold an empty space → **ADHD home (six anchors)**.

**I want to… (5.1)** — the gold bar just above the bottom row, on every screen (swipe up on it for all apps). Tap it and choose a job (Message, Call, Pay, Study,
Ask, Read, Listen and watch, Go somewhere, Plan and remember, Buy, Take a photo or make, House and devices,
Find a file) to see just the apps that do it. Or type: "pay the bill", "music", "the green one".

**You were going to… (5.1)** — whatever you pick in *I want to…* is held for you. If you come back home
without finishing, a gold line at the top says what you were going to do: tap it to go straight back,
or **Done** to clear it. It fades by itself after 45 minutes.

### Meetings screen, and starting lessons in Claude (5.2)

With the ADHD home on, home is just the clock and date (5.4). Swipe once for **Electric** (7.5), twice for your six anchors and the **I want to…** bar, three times for **Meetings**, four times for **Lessons** (7.6); your app pages follow after. Home always brings you back to the clock.

The Study screen was taken out in 7.7 (see the end). It had a button for each subject: Personal Bible study, Ministry drill, Meeting preparation, BHI,
RHS Level 2, Maths, English, Conversation role-play and Business lesson. Each button starts that subject's
own Claude lesson task when you choose, and opens it in Claude. The lesson opens with "Where you are":
how far behind or ahead you are and a kind plan to catch up. The button shows when you last did it and your pace.

**Start** opens Claude with a short request already typed in: tap send, and Claude starts that subject's
own scheduled lesson task straight away (passing it the "where you are" note). The lesson then arrives just
as the scheduled one does. Nothing to set up.

**Meetings** shows the next midweek meeting (Our Christian Life and Ministry) and Watchtower study, each with
its date, a live countdown and "Study it by …", turning amber in the last 24 hours. The midweek card lists the
week's Bible reading and parts; the Watchtower card shows the study article. **Read it** opens it on
wol.jw.org, **JW Library** opens the app, and **Prepared** ticks it off. Press and hold "Meetings" to set your
meeting times (starting at Thu 19:25 and Sun 10:00).

### Phone and tablet (5.6)

The same app works on an Android tablet. Tablets (600dp wide and up) use the wide, bookmatched wood
set and the full high-street picture; phones use the tall set.

**Study sync:** lesson pace and meeting "Prepared" ticks are shared between phone and tablet through
Google Calendar, which both already sync. Starting a lesson adds a 30-minute "Study: BHI" entry; ticking
Prepared adds an all-day "Prepared: …" entry. The first time, the app asks for calendar access and which
Google account to use — pick the same account on both devices. Change it later: press and hold an empty
space → **Study sync (phone and tablet)**.

### Electric (7.5)

The screen after the clock shows the house's electric, from the files the Home Watch tablet copies to Google Drive
once an hour: the house now, always-on, today's cost and the last 7 days. It says how old the figures are and turns red
when they are more than 2 hours old. **House on its own**: set the day you leave, and it averages the whole days you're
away, next to the quietest 5 days before.

Tap **Connect** once and pick `status.txt` and `days.csv` in Android's file picker. The app can then read just those two
files; there is no Google sign-in and nothing about your home is kept in this code.

**Smart things** on the same screen holds other apps' own widgets, such as Tapo's on/off button. Tap **Add**, choose the
button and then the plug. Tapo does the switching with its own sign-in; this app never sees a password. **Change** makes
a button taller, shorter, half or full width, or removes it.

### Calm notifications, Focus mode and Privacy check (6.0)

**Calm notifications:** with notification access switched on, non-urgent notifications (shops, news, apps nagging)
are taken out of the notification shade and kept for a digest at set times (12:30, 18:00 and 20:30 to start).
Calls, messages, alarms, calendar, banks and security codes, Claude lessons and Home Watch (ntfy) alerts always
come straight through. Open it from the digest notification or Home settings → **Calm notifications (digest)**;
any app can be set to "Always let this app through".

**Focus mode:** starting a lesson starts 45 minutes of focus. The anchors page shows only study apps (Claude,
JW Library, Docs, Calendar, Keep, Spare Minutes…) and when focus ends; opening anything else asks
"Open anyway?" rather than blocking. Home settings → **Focus mode** for 25/45/60 minutes or to turn auto-start off.

**Privacy check:** Home settings → **Privacy check** lists which apps can see your location, microphone, camera,
contacts, texts, call history and calendar, with each app one tap from its permission settings, plus links to
Google's Data & privacy, ad settings, advertising ID and the default-browser setting.

### Spare Minutes (5.8)

A reading app built in: open **Spare Minutes** from All apps (gold open-book icon) or *I want to… → Read*.
Pick how many minutes you've got (5, 10, 20, 40 or any) and Gardens, Watches or Both; **Give me one to read**
suggests a long read that fits. Tabs: **Learn** (27 serious articles on garden design, horticulture and horology),
**Industry news** (latest from Pro Landscaper, Gardeners' World, Monochrome, Worn & Wound, Fratello and WatchPro,
with pictures) and **Read** (what you've finished).

Articles open **inside the app**, never in Chrome: the page is fetched in the background and Mozilla's
Readability (the engine behind Firefox Reader View, Apache 2.0, in `assets/reader/`) lifts out the text and
pictures into a calm dark-and-gold reader, with a reading-progress line, A−/A+ text size and a **Finished ✓
Mark as read** button at the end. **Original** shows the publisher's page itself, still in the app — useful for
interactive articles such as Bartosz Ciechanowski's *Mechanical Watch*.

### Quiet Quality icons

The app carries the Quiet Quality icon pack (81 icons) and puts it on every matching app
by itself the first time J Lewis Home opens after the update, and on any matching app you install later.
Apps are matched by package name, then by name. Press and hold an empty part of the home screen for
**Use Quiet Quality icons on all apps** (puts them on again, including any you changed back) or
**Remove Quiet Quality icons** (brings back any icon of your own that they replaced).
If you change one app's icon by hand, or choose *Go back to original icon*, that app is left alone.

### Daily wallpaper

J Lewis Home puts up a different picture each day from seven wallpapers
(six polished woods — burr walnut, ribbon mahogany, smoked tiger oak, Macassar ebony,
burr elm and curly claro walnut — and the high-street family scene), in turn — so one for each day of the week. It changes at
midnight, or the next time you go home after midnight. Only the home screen changes; the lock screen is left alone.

Press and hold an empty part of the home screen for **Daily wallpaper: on/off** and
**Next wallpaper now**. Choosing **Change wallpaper** yourself turns the daily change off,
so your choice isn't replaced. To change the set, swap the pictures in
`app/src/main/assets/wallpapers/` (they show in name order).

### Art Deco edition

- **Moon-phase watch dial** clock (sweeping seconds at 8 beats a second like a 28,800 vph automatic, Breguet hands, IIII, date at 3, tonight's moon at 6). Tap for alarms.
- **Art Deco lettering** (Limelight, Poiret One and Josefin Sans, all under the SIL Open Font Licence).
- **Gold-trimmed dark glass** bottom row.
- **One-tap gold restyle:** press and hold an empty part of the home screen → *Gold restyle all apps*.
  Icons you made yourself are kept; *Remove the gold restyle* undoes it.
- **BHI study** icon and the line under the clock: shows your lesson and session and opens your lessons.

### Clean Sweep

Makes "deleted" mean gone for good. Find it in All apps, or press and hold an empty space → *Clean Sweep*.
It empties the phone's Recently deleted, finds hidden bins, leftover thumbnails and `LOST.DIR`,
and links to the Google Photos, Drive and Gmail bins. It needs **All files access** (it asks), and
nothing leaves the phone.

### App Tidy

Shows every app by when you last opened it (never in a year / not for 2 months / recently) with its
size, flags several apps doing the same job, and lists other password apps to move into 1Password.
**Remove** uses Android's own confirm screen; built-in apps can only be turned off.

### Pages and folders (4.0)

- **Pages:** swipe with your finger to the right for the next page, left to go back (the usual way
  round is a setting). To add a page, drag an app to the screen's edge and hold; empty pages vanish.
- **Grid:** spaces fill the page right down to the bottom row. While dragging, every space shows its
  outline and the one under your finger lights up; the drop lands exactly where you let go.
- **Folders:** drop an app onto another to make a folder; drop more onto it to add. Tap to open,
  tap the name to rename, drag an app out to take it out.

### App Timers (4.1)

A daily allowance for apps you choose (AliExpress, Vinted, eBay and Temu are picked for you if
installed): one shared pot of minutes, or a limit per app. One-minute warning; then the app is
covered by *Time's up* and you're sent home until midnight, with one "5 more minutes" a day.
Needs Usage access and Display over other apps; runs as a quiet background service.

### Notebook (4.2)

Live transcription onto a fine notebook page: ivory grained paper, ruled lines, red margin, gilt edge
and ribbon. Words appear in paler ink while being worked out, then in full ink. Handwriting: Pinyon
Script (copperplate), Petit Formal Script, or Homemade Apple; inks: blue-black, black, sepia, green.
Pages are dated, saved on the phone, shareable. Uses the phone's own speech recognition (on-device
where available). Fonts under the SIL OFL / Apache 2.0 licences included in `assets/fonts`.

**4.3:** the Notebook keeps writing in the background (screen off or another app open), with a
notification to see the page or stop. **Export:** *Send .md to Claude to check* shares the page as a
Markdown file straight to the Claude app with a request to check it; or share / save it to Downloads.

### Quality Finder (4.4)

The Quiet Quality Finder page as its own app (own icon in any launcher, and in J Lewis Home's
All apps). Price tags and size filters are remembered on the phone; Vinted and eBay buttons open
their apps.

### Website shortcuts (4.5)

J Lewis Home now accepts shortcuts from other apps. In Chrome, open a site, tap the three dots →
**Install and create shortcut** (or **Add to Home screen**), and it lands on your home screen.
Drag it, put it in a folder or the bottom row, and use **Change icon** to give it one of your own.
Drop it on the remove bar to take it off; Chrome is told it's gone.

## Lewis George (6.1)

The app is now called **Lewis George**. The icon is a watercolour black Cockapoo on grass, and the full logo with the linked calligraphy sits at the top of the main screen and the home settings menu.

## Refined six apps (6.2)

The six anchors now show each app's own icon (your Quiet Quality or chosen picture), larger, rounded, with a soft shadow and a fine gold edge, and quiet spaced lettering underneath. Switch back to the coloured shapes in home settings: "Six apps".

## See-through glass (6.3)

Each of the six icons' plain background colour is now about 40% see-through, so the wood shows through like frosted glass; lettering and emblems stay fully solid. Turn it off in home settings: "Six apps: see-through glass".

## Plant quiz (6.4)

A fifth screen quizzes you on plants three ways: **Describe it** (see the botanical name, say what you know, check the card), **Spell it** (see the common name, type the botanical name; wrong letters are underlined) and **Name it** (see the description, recall the names). It starts with 44 common garden plants; add plants from your RHS lessons by copying the lesson and tapping "Add from a lesson", or with Share → "Add to plant quiz". Three right in a row counts as known; missed plants come back first.

## Bible reading (6.5)

Under the meetings on the Meetings screen: every Bible book with a tick box for each chapter. Tap a chapter number to read it (New World Translation study edition from wol.jw.org, shown in the app), then tap "Finished ✓ Tick" to mark it. Press and hold to open it in JW Library instead. "Next to read" picks up after your furthest ticked chapter. Clear all ticks in home settings: "Bible reading: clear all ticks".

## Plants from the Education Charter (6.6)

The plant quiz now uses only the plants in the "Plant names to learn" table of the Education Charter. A daily scheduled task copies that table into an all-day Google Calendar entry ("Lewis George plant list 1", 1 Dec 2026, tagged [jlewis:plants], one `PLANT | botanical | common | family | habit | care | lesson` line per plant), and the Plants screen reads it from the phone's calendar. "Check for new plants" syncs straight away. The starter set is still available from the plant set button.

## Subject screens (7.0)

After Meetings there is one screen per subject: RHS, BHI, English, Maths, Business, Technical drawing, Handwriting and Spiritual. Each shows where you are, weak points first, a **Test myself** button (10 cards: weak and missed first, then the ones not seen for longest; Got it / Missed; three right in a row clears a weak point) and **Read all cards**.

- Cards come from one Markdown file per subject (`subject:`, `updated:`, `where I am:`, `## sections`, `### question` cards, `tags:`, `weak:`). The eight current files are built in (`assets/cards`). Replace one by sharing it to **Add to my study cards**, opening it with Lewis George, or "Replace this subject's card file" on its screen. A newer file can also arrive by calendar: an all-day event whose description starts `[jlewis:cards:<id>]` (or `[jlewis:cards:<id>:2]`… for long files) followed by the file. The newest `updated:` date wins.
- RHS also turns every plant from the Education Charter calendar list into a card, and keeps the plant spelling quiz ("Spell plant names").
- Handwriting shows the next Palmer lesson with Done and Repeat; Spiritual shows today's paragraphs with a JW Library button and no scores.
- Test results and the Palmer lesson number are copied to an all-day calendar entry per subject (`[jlewis:cardstate:<id>]`, "Lewis George progress: …" on 1 Dec 2026), so phone and tablet stay in step.

## Typed answers (7.1)

Test mode now has a box to type the answer (no autocorrect). Numbers and short answers are marked automatically (7 × 8 → 56, 342 × 11 → 3762, Ecclesiastes 4:12, millimetres). Longer answers show what you wrote above the real answer, with the key words you used in green and a count ("You used 5 of 7 key words"), and you choose Got it or Missed. "I don't know – show me" counts as missed.

## RHS course text (7.3)

Under the RHS cards: the RHS Level 2 Course Text, with a list of chapters (tap one to open it there) and "Carry on where I stopped". The reader has Contents (jump to any chapter or section), A− / A+ and the four diagrams from the doc. The text is built in (`assets/coursetext/rhs.md`); share a newer Markdown export of the doc to "Add to my study cards" to replace it.

## Real photos in the course text (7.4)

Under three of the RHS diagrams there is now a real photograph from Wikimedia Commons, loaded when the phone is online and hidden when offline: a leaf section under the microscope (Jon Houseman), a female courgette flower cut in half (Pollinator) and a tomato leaf stoma by electron microscope (Louisa Howard, public domain). Each caption credits the photographer and links to the file's licence page. In the Markdown they are written `!photo[caption | credit | Commons file name]`.

## One Lessons screen (7.6)

The eight subject screens are now one **Lessons** screen after Meetings, with a button per subject, each with its own colour and picture. Tap one for its weak points, Test myself, cards, plants and course text, exactly as before; "All lessons" or Back returns to the buttons. A half-finished test is kept if the screen refreshes.

- **My lessons** (gold button) and **Open my lesson** (on RHS, BHI, English, Maths, Business and Technical drawing) open the My lessons page, where Claude teaches, sets questions with answer boxes and marks them. It opens over the home screen in the browser's slim panel (a custom tab), signed in to Claude there, with no API key; the app never sees the password.
- If the panel doesn't suit a device, home settings can switch it to the Claude app.
- Opening a subject's lesson counts towards its pace and starts Focus mode, as Start does, using the same calendar entry (at most one a day from this button).
- Results marked on the My lessons page are kept there and are separate from the card scores in the app.

## Study screen taken out (7.7)

Lessons now covers it. The three lessons that only the Study screen could start have moved: **Start Bible study** and **Start ministry drill** are on Spiritual, and **Start conversation role-play** is on Business. They open Claude with the request typed in, as before. The "ahead or behind" line for each subject is no longer shown, but lesson starts are still recorded in the calendar.

## Next assignment on the Meetings screen (7.8)

The next meeting assignment is now the headline at the top of the Meetings screen, with its date, how many days are left and up to three more after it. It turns amber in the last week.

- Android doesn't let one app look inside another, so assignments come through the calendar: in NW Publisher, open an assignment, tap **Add to Calendar** and save it to the calendar called **Kingdom**.
- Counted: one-off events in the Kingdom calendar, and any event with `[jlewis:assignment]` in its description. Repeating events, assemblies and conventions are left out.
- The calendar is read each time the home screen comes back into view, on the phone and the tablet.
