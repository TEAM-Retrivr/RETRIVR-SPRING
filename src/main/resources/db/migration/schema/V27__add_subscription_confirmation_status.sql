alter table subscription add column payment_confirmation_status varchar(20);
alter table subscription add column cancellation_requested_at timestamp(6);
alter table subscription add column cancellation_payment_id varchar(255);

alter table subscription add constraint subscription_payment_confirmation_status_check
    check (payment_confirmation_status in ('PENDING', 'SUCCEEDED', 'FAILED'));

-- 기존 진행 중인 시작 요청은 결제 복구 작업이 이후 같은 필드를 갱신한다.
update subscription set payment_confirmation_status = 'PENDING' where status = 'START_PENDING';
-- PAYMENT_FAILED 자체로는 과거 갱신 실패와 구분할 수 없으므로 최신 즉시 결제 실패/보상 완료 증거가 필요하다.
update subscription s set payment_confirmation_status = 'FAILED'
where s.status = 'PAYMENT_FAILED'
  and exists (select 1 from payment p
      where p.id = (select latest.id from payment latest where latest.organization_id = s.organization_id
                    order by latest.created_at desc, latest.id desc limit 1)
        and p.status in ('FAILED', 'REFUNDED') and p.scheduled_billing_at is null
        and not exists (select 1 from membership_pass mp where mp.payment_id = p.id));

-- 활성 구독의 기존 성공 이력은 실제 성공 결제/예약을 증명할 수 있는 경우만 복원한다.
update subscription s set payment_confirmation_status = 'SUCCEEDED'
where s.status = 'ACTIVE'
  and exists (select 1 from payment p where p.organization_id = s.organization_id
      and ((p.status = 'SCHEDULED' and p.port_one_schedule_id = s.payment_schedule_id)
           or (p.status = 'SUCCESS' and exists (
                select 1 from membership_pass mp where mp.payment_id = p.id
                  and mp.subscription_id = s.id and mp.status = 'ACTIVE'))));

-- 배포 이전의 미확정 해지 및 PG 취소 완료는 해지 시각과 최신 예약 이력이 일치할 때만 복원한다.
-- 쿠폰 재예약 등 이전 요청의 취소 또는 자동 해지를 성공으로 추정하지 않는다.
with candidates as (
    select s.id as subscription_id, s.canceled_at, p.id as payment_id, p.status, p.failed_at, p.canceled_at as payment_canceled_at
    from subscription s
    cross join lateral (
        select p.id, p.status, p.failed_at, p.canceled_at
        from payment p
        where p.organization_id = s.organization_id and p.created_at <= s.canceled_at
        order by p.created_at desc, p.id desc
        limit 1
    ) p
    where s.status = 'CANCELED' and s.canceled_at is not null
)
update subscription s set cancellation_requested_at = c.canceled_at, cancellation_payment_id = c.payment_id
from candidates c
where s.id = c.subscription_id
  and ((c.status in ('SCHEDULE_CANCEL_PENDING', 'SCHEDULE_CANCEL_UNKNOWN') and c.failed_at >= c.canceled_at)
       or (c.status = 'SCHEDULE_CANCELED' and c.payment_canceled_at >= c.canceled_at));
