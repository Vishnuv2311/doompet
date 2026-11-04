# Scene reports

What the admin portal reads to review reports of Our AI scenes. Play requires an app that makes AI content to let people report it from inside the app (AI-Generated Content policy). The app's flag button files a report through the `reportScene` function.

Reports are in Firestore `sceneReports/{jobId}`. Only the server writes them, and no client rule matches them, so the portal reads them with admin access.

| Field | Type | Meaning |
|---|---|---|
| `jobId` | string | The `sceneJobs` document the report is about. |
| `uid` | string or null | The job's owner. If the job is gone, the caller; null if they were signed out too. |
| `reason` | string | `sexual`, `violent`, `hate`, `real_person`, `copied` or `other`. |
| `revision` | number or null | The job's revision when reported. The frames are in `results/{uid}/{jobId}/r{revision}.doompet`. |
| `found` | boolean | False if the job had already been cleaned up, so there's nothing left to look at. |
| `at` | timestamp | When it was last reported. |

To review one, read the job's `description` and open its pack. The plan and source pictures are under `sceneData/{uid}/{jobId}/`.

There is one report per job. Reporting again changes `reason`, `revision`, `found` and `at`, and keeps any other field, so the portal can add its own such as `reviewed`.

**Time limits.** A job, its words and its frames are deleted 30 days after it started, whether or not it was reported, as the privacy policy says. A report is deleted 30 days after it was last made. Deleting an account deletes its reports. Review soon: a report on an old scene can outlive what it points at.

The server doesn't act on a report. Nobody is told, and no scene or account changes, unless the portal does it.
