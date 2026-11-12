# Scene reports

What the admin portal reads to review reports of Our AI scenes. Play requires an app that makes AI content to let people report it from inside the app (AI-Generated Content policy). The app's flag button files a report through the `reportScene` function, which works signed in or signed out.

Reports are in Firestore `sceneReports/{jobId}`. Only the server writes them, and no client rule matches them, so the website reads them through the `admin` function (`functions/src/admin*.ts`), with the rules unchanged.

| Field | Type | Meaning |
|---|---|---|
| `jobId` | string | The `sceneJobs` document the report is about. |
| `uid` | string or null | The job's owner (not the reporter). |
| `revision` | number or null | The job's revision when last reported. The frames are in `results/{uid}/{jobId}/r{revision}.doompet`. |
| `found` | boolean | Always true. Kept for older reports; see below. |
| `reason` | string | The latest signed-in reason, or the first signed-out one if no signed-in user has reported. `sexual`, `violent`, `hate`, `real_person`, `copied` or `other`. |
| `count` | number | Signed-in users who reported it. Each user counts once. Missing if none has. |
| `reasons` | map of reason to number | `count` split by reason. |
| `anonCount` | number | Signed-out reports, at most 50. Missing if none. |
| `anonReasons` | map of reason to number | `anonCount` split by reason. |
| `at` | timestamp | When a signed-in user last reported it, or when the report was first made. Signed-out reports never move it. |
| `reviewed` | boolean | The portal's own field: true once someone has looked at the report. Missing counts as false. |
| `reviewedAt` | timestamp | The portal's own field: when it was marked reviewed. Removed when the mark is undone. |
| `reviewedTotal` | number | The portal's own field: `count + anonCount` when it was marked reviewed (a missing number is 0). Removed when the mark is undone. |

**A reviewed report comes back.** People can report a scene after it was reviewed, and `reportScene` merges into the same document, so `reviewed` stays true. The portal therefore treats a report as open when `reviewed` isn't true, or when `count + anonCount` is above `reviewedTotal` (missing counts as 0). A report that came back is listed under To review again, with how many reports are new since the review, and counts on the home page. Marking it reviewed again takes in the new total. The home page's number counts the open ones among the newest 200 reports by `at`, the same ones the list shows.

Each signed-in reporter also has `sceneReports/{jobId}/by/{uid}` (`uid`, `reason`, `at`), which is how a user counts once. A second report from the same user changes nothing.

Signed-out reports can come from anyone with the app, so they are tallied apart and stop counting at 50. Weigh `count` over `anonCount`.

To review one, read the job's `description` and open its pack. The portal reads the pack, not `sceneData/` (the plan and source pictures stay there, unread), and it never reads `by/` or shows a reporter.

There is one report document per job. Reports are merged into it, so the portal's own fields, `reviewed`, `reviewedAt` and `reviewedTotal`, stay. The admin site writes only those three, by `update` in a transaction that reads the totals first, so marking a report whose document was cleaned up fails and creates nothing. It lists a report whose job is already deleted as gone, with no words or pack, and it can still be marked reviewed.

**No document for a missing job.** A report on a job that doesn't exist (already cleaned up, or a made-up id) records nothing, and the app is told it was reported either way. Reports made before this change may still have `found: false`; there is nothing left to look at for those.

**Time limits.** A job, its words and its frames are deleted 30 days after it started, whether or not it was reported, as the privacy policy says. A report and its `by` documents are deleted 30 days after `at`. Deleting an account deletes the reports on its jobs and its own marks under `by`. Review soon: a report on an old scene can outlive what it points at.

The server doesn't act on a report. Nobody is told, and no scene or account changes, unless the portal does it.
