-- Fails (and BigQuery emails the query's owner) when a reel app version stopped being counted.
-- Run as a daily scheduled query on the Analytics export (Firebase console: Project settings, Integrations,
-- BigQuery, Google Analytics). Replace analytics_XXXXXXXXX with the export's dataset.
--
-- One detect_check event per reel app per finished day per phone (health/DetectHealth): result is counted,
-- viewer_only (the reel viewer was seen but no reel told apart: a renamed view or label) or not_found (the
-- viewer itself wasn't found). A version where most phones that used it count nothing has broken detection.
DECLARE broken STRING;

WITH checks AS (
  SELECT
    (SELECT value.string_value FROM UNNEST(event_params) WHERE key = 'app') AS app,
    (SELECT value.string_value FROM UNNEST(event_params) WHERE key = 'app_version') AS app_version,
    (SELECT value.string_value FROM UNNEST(event_params) WHERE key = 'result') AS result
  FROM `reality-check-36679.analytics_XXXXXXXXX.events_*`
  WHERE event_name = 'detect_check'
    AND _TABLE_SUFFIX = FORMAT_DATE('%Y%m%d', DATE_SUB(CURRENT_DATE(), INTERVAL 1 DAY))
),
by_version AS (
  SELECT app, app_version, COUNT(*) AS phones, COUNTIF(result = 'counted') AS counted
  FROM checks
  WHERE result != 'not_found'  -- someone who never opened the reels isn't a failure
  GROUP BY app, app_version
)
SELECT STRING_AGG(FORMAT('%s %s: %d of %d phones counted', app, app_version, counted, phones), '; ')
INTO broken
FROM by_version
WHERE phones >= 5 AND counted / phones < 0.5;

IF broken IS NOT NULL THEN
  SELECT ERROR(CONCAT('Reel detection broke: ', broken, '. Fix config/detectors (docs/remote-config.md).'));
END IF;
