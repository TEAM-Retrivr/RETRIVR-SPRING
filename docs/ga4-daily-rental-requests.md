# GA4 daily rental request count (RTR-386)

- KST 00:10 daily; yesterday's persisted request rows (created_at >= yesterday 00:00, < today 00:00).
- Counts both item and locker rental requests (excluding locker extension requests). Approval, return and rejection do not change the count. Organizations without any new request have no event, i.e. a total of zero.
- One event per organization and aggregation_date. Event name: rental_requests_daily_total. Event params: organization_id (string), aggregation_date (YYYY-MM-DD string), rental_request_total (number). Required client_id must be a dedicated test/analytics browser ID already used in the target stream. No borrower information or user_id is sent.
- A separate worker keeps analytics HTTP calls off the existing scheduling thread and out of rental request transactions.

## Configuration (server .env)

```dotenv
GA4_MODE=OFF
GA4_MEASUREMENT_ID=
GA4_API_SECRET=
GA4_CLIENT_ID=
GA4_CRON=0 10 0 * * *
```

Modes: OFF (default, no query or HTTP), VALIDATE_ONLY (strict debug endpoint, no reporting events), SEND (validate then submit).
Use different credentials/client IDs and dedicated data streams for dev/prod. Never commit the values of the secret or client ID or enable HTTP wire logging. The repo's docker-compose.yml already passes .env via env_file. The EC2 deployment uses a server-local compose file: add equivalent entries to its app environment if it uses explicit mappings instead of env_file. Recreate only the Spring container when changing variables; a simple restart cannot refresh container env. Do not enable SEND in production until test stream verification passes.

## Validation

1. Supply the dedicated test stream's values through the team's secret-management mechanism. Enable VALIDATE_ONLY and verify the scheduled job's validation-success log. The debug endpoint does not validate credentials or ingest events.
2. Change test stream to SEND. Verify event appearance in GA4, register aggregation_date and organization_id as event-scoped custom dimensions, and rental_request_total as a numeric custom metric. Compare the sum of that metric (not event count) against the database aggregation for the same date.
3. Review delivery history:

```sql
select aggregation_date, organization_id, rental_request_total, status, claimed_at, finished_at
from ga4_daily_rental_request_delivery
order by aggregation_date desc, organization_id;
```

For an independent DB total (replace the date with the KST aggregation day):

```sql
select organization_id, count(*) as rental_request_total
from (
  select organization_id, created_at from rental
  union all
  select organization_id, created_at from locker_rental
) requests
where created_at >= date '2027-01-01'
  and created_at < date '2027-01-01' + interval '1 day'
group by organization_id
order by organization_id;
```

## Duplicate prevention and failure handling

The database primary key (aggregation_date, organization_id) is claimed in a committed transaction before the collect POST. Multiple runs/instances cannot send the same pair again. ACCEPTED means HTTP 2xx receipt, not proven GA4 ingestion. REJECTED means non-2xx, UNKNOWN means transport failure; SENDING remains if the process dies after claiming or cannot record the result. No automatic resend in any of these cases because a request might have reached Google and GA4 offers no custom event exactly-once guarantee. Validate-only requests leave no claim; validation failure sends no collect request. Reconcile ambiguous results against GA4 before any manual resend. This favors avoiding inflated counts over silently retrying ambiguous requests. The job processes only yesterday, so a server outage at scheduling time needs explicit recovery/reconciliation rather than automatic backfill.

Official references: [validation](https://developers.google.com/analytics/devguides/collection/protocol/ga4/validating-events), [implementation](https://developers.google.com/analytics/devguides/collection/protocol/ga4/verify-implementation?client_type=gtag), [protocol](https://developers.google.com/analytics/devguides/collection/protocol/ga4/reference).
