# Hifz Companion user guide

## Install

Install [Hifz Companion from Google Play](https://play.google.com/store/apps/details?id=ca.salmanfs.hifzcompanion). Updates arrive automatically. It needs Android 8.0 or newer.

## Setup

Hifz Companion plans and tracks your revision. You can peek at a page before you recite it, but to read or memorize, use your own mushaf (printed Qur'an). For the Madinah layout, [Quran for Android](https://play.google.com/store/apps/details?id=com.quran.labs.androidquran) is a mushaf app with the same page numbers. For IndoPak with 15 lines, [Quran - Naskh](https://play.google.com/store/apps/details?id=com.quran.labs.androidquran.naskh) has the same pages, numbered from 2.

Setup asks which mushaf you use, so that pages and page numbers in the app match it. It shows a sample page of each, the one where juz 30 starts. Tap a page to see it large, and swipe or use the tabs to compare:

| Layout | Print it follows | Pages | Juz 30 starts on |
|---|---|---|---|
| Madinah, 15 lines | King Fahd Complex | 604 | page 582 |
| IndoPak, 15 lines | Qudratullah | 610, numbered 2 to 611 | page 587 |
| IndoPak, 13 lines | Taj Company | 847, numbered 2 to 848 | page 819 |

Most IndoPak copies count the title page, so Al-Fatihah is on page 2. If yours has it on page 1, change **Al-Fatihah is on**, or answer which number is on the sample page in your copy, which sets it too. If juz 30 starts on another page in your copy, it's a different print and the app's pages won't match it.

Next, choose the pages you have memorized by page, surah or juz. On the **Pages** tab, **Add these pages** adds the numbers you type to what is already selected. Connecting Google Drive is optional; everything else works offline. The last step shows the plan the app worked out from your pages: how much to review each day, and the order for new memorization. You can just tap **Finish**, and change any of it later in **Settings**.

## Changing the mushaf layout

Open **Settings → Mushaf (Quran print layout)** and tap **Mushaf layout**, or **Compare sample pages** to choose by how a page looks. The same page number holds different ayahs in each layout, so the app works out which of the new pages you've memorized from the ayahs on them, and tells you the result before it changes anything:

- A page counts as memorized when you've memorized at least half of it. Pages that then hold some new ayahs, and pages left out, are listed. You can change them in **Current memorization**.
- Each page gets the schedule and past ratings of the ayahs on it. Where it takes in parts of two pages, it follows the one that needs more work.
- A daily goal you chose is changed to about the same amount of Qur'an in the new pages.

Your pages in the old layout are kept. If you change back, they return as they were, with the reviews you did in between added.

## New memorization

The dashboard suggests the next page to memorize, following the direction (forward from Al-Fatihah or backward from An-Nas) and the unit (surah, juz or page) in **Settings → Memorization**. It finishes a surah or juz you're partway through before starting another. When you've memorized the page, tap **Mark as memorized** so it starts on the new-page schedule. Tapped it by mistake? Tap **Undo**.

## Daily revision

Pages are in three groups:

- **Recently memorized:** new pages, reviewed often until they settle.
- **In regular review:** settled pages. Each one is scheduled to come up at least once per review cycle, which the app sets from how much you've memorized (for example all 30 juz every 15 days, at about 40 pages a day, or 57 of the smaller 13-line pages). You can change the cycle or the daily goal in **Settings**, and the app suggests new values as you memorize more. Settings also shows the recommended values whenever yours differ, with **Use these**. After 4 weeks of reviews, it also suggests changes from how your reviews went: a longer cycle if pages keep coming up late because the daily goal is too much, a shorter one if many come back Weak or Failed, and a higher goal if you regularly review more. Settings shows the last 4 weeks under the review plan.
- **Needs practice:** pages rated Weak or Failed, reviewed at short intervals until they are strong again.

**Today's review** on the dashboard lists the pages to recite today, with **Start today's session** under them. Most have no label; **New** and **Needs practice** mark pages from those two groups. The other lists show when each page is due, such as **Due tomorrow** or **3 days overdue**. Tap a page to see its group, its next review and its past ratings.

Forgot how a page starts? Hold **Hold to peek**, above the ratings, and the page shows with the lines of your mushaf. Let go and it's hidden again. With TalkBack or a keyboard, a tap opens the page and another one hides it. Where a surah ends or starts partway down a page, the app keeps that part with the rest of its surah, and a line such as **Page 551** marks where it is in your mushaf. The Madinah lines are those of the older print (1405H); newer prints break most pages a little differently.

Rate each recitation honestly:

| Rating | Meaning | Effect |
|---|---|---|
| Strong | Fluent and confident | Pages in regular review can wait until late in your review cycle. New pages settle faster. Two in a row take a page out of Needs practice |
| Good | Correct with minor hesitation | Pages in regular review usually come back a little sooner than after Strong. New pages settle at the normal pace |
| Weak | Needed prompting or hesitated repeatedly | Moves to Needs practice and comes back tomorrow |
| Failed | Could not complete it reliably | Moves to Needs practice and comes back tomorrow, then more often than after Weak |

The **ⓘ** beside the rating question shows this in the app.

On a page of a surah of 2 to 4 pages, tick **Rate all of** (the surah's name) before rating if you recited the whole surah. Every page of it gets the rating, and those later in the session don't come up again. Pages that weren't on today's list are logged as extra reviews. The checkbox shows once the whole surah is memorized, and pages you already rated today keep their rating.

To fix a rating by mistake, open **Today's activity** and change it.

Use **Log memorization or extra review** for pages reviewed outside today's session, or newly memorized pages that weren't the suggested one. On the **Pages** tab, type a page number, or a first and last page, check the count above, then tap a rating.

On a day with nothing due, the app offers a few pages ahead of time, marked **Extra**. Tap the label to see when the next page is due.

On your weekly summary day, the dashboard shows how the week went compared with the week before. The latest week stays in **Statistics**.

## Back up and restore

Backups go to a private area of your Google Drive that only Hifz Companion can see; they don't appear among your Drive files.

- **Back up:** open **Settings → Backup & restore** and tap **Back up to Google Drive**. You can also turn on automatic daily backup there and choose its time (2 AM by default). It starts once you have backed up by hand, which signs you in. If automatic backups keep failing, Settings shows why, and you get a notification after 3 days, or straight away if you need to sign in to Google Drive again.
- **Restore** (after reinstalling or on a new phone): tap **Restore from Google Drive** during setup, or in **Settings → Backup & restore**, and choose the same Google account. In Settings the app asks first, because the backup replaces the pages, reviews and settings on the phone.

Each backup replaces the previous one.

## Reminders

Turn on reminders in **Settings** and choose the morning and evening times and the weekly summary day. Allow notifications when asked. If Settings shows **Allow on-time reminders**, tap it so reminders arrive on the minute rather than up to an hour late.

## Troubleshooting

- **Reminders are late or missing:** tap **Allow on-time reminders** in Settings, check that notifications are allowed, and make sure battery settings don't restrict Hifz Companion.
- **No backup found:** choose the Google account that made the backup.
