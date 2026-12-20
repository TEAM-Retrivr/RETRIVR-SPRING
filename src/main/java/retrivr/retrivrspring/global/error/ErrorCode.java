package retrivr.retrivrspring.global.error;

import lombok.Getter;
import lombok.ToString;
import org.springframework.http.HttpStatus;

@Getter
@ToString
public enum ErrorCode {

    // 1000: Success Case
    SUCCESS(HttpStatus.OK, 1000, "정상적인 요청입니다."),
    CREATED(HttpStatus.CREATED, 1001, "정상적으로 생성되었습니다."),

    // 2000: Common Error
    INTERNAL_SERVER_EXCEPTION(HttpStatus.INTERNAL_SERVER_ERROR, 2000, "예기치 못한 오류가 발생했습니다."),
    NOT_FOUND_EXCEPTION(HttpStatus.NOT_FOUND, 2001, "존재하지 않는 리소스입니다."),
    INVALID_VALUE_EXCEPTION(HttpStatus.BAD_REQUEST, 2002, "올바르지 않은 요청 값입니다."),
    UNAUTHORIZED_EXCEPTION(HttpStatus.UNAUTHORIZED, 2003, "권한이 없는 요청입니다."),
    ALREADY_DELETE_EXCEPTION(HttpStatus.BAD_REQUEST, 2004, "이미 삭제된 리소스입니다."),
    FORBIDDEN_EXCEPTION(HttpStatus.FORBIDDEN, 2005, "인가되지 않는 요청입니다."),
    ALREADY_EXIST_EXCEPTION(HttpStatus.BAD_REQUEST, 2006, "이미 존재하는 리소스입니다."),
    SEARCH_LOG_NOT_FOUND_EXCEPTION(HttpStatus.NOT_FOUND, 2007, "존재하지 않는 검색 로그입니다."),
    BAD_REQUEST_EXCEPTION(HttpStatus.BAD_REQUEST, 2008, "잘못된 요청입니다."),
    UNSUPPORTED_NOTIFICATION_MESSAGE_TYPE(HttpStatus.INTERNAL_SERVER_ERROR, 2009, "지원하지 않는 알림 메시지 타입입니다."),
    VERSION_CONFLICT(HttpStatus.CONFLICT, 2010, "데이터가 변경되었습니다. 다시 조회해 주세요."),

    // 3000: Organization Error
    NO_SEARCH_KEYWORD_EXCEPTION(HttpStatus.BAD_REQUEST, 3000, "단체 찾기 요청 키워드가 없습니다."),
    BLANK_SEARCH_KEYWORD_EXCEPTION(HttpStatus.BAD_REQUEST, 3001, "단체 찾기 요청 키워드가 공백입니다."),
    DO_NOT_ENCODED_SEARCH_CURSOR(HttpStatus.INTERNAL_SERVER_ERROR, 3002, "커서 인코딩 중 문제가 발생했습니다."),
    INVALID_SEARCH_CURSOR(HttpStatus.BAD_REQUEST, 3003, "단체 찾기 요청 중 cursor 가 잘못되었습니다."),
    NOT_FOUND_ORGANIZATION(HttpStatus.NOT_FOUND, 3004, "존재하지 않는 단체입니다."),
    ORGANIZATION_MISMATCH_EXCEPTION(HttpStatus.FORBIDDEN, 3005, "요청한 리소스가 해당 조직에 속하지 않습니다."),

    // 4000: Item Error
    NOT_FOUND_ITEM(HttpStatus.NOT_FOUND, 4000, "존재하지 않는 물건입니다."),
    NOT_FOUND_ITEM_UNIT(HttpStatus.NOT_FOUND, 4001, "존재하지 않는 물건 고유번호입니다."),
    NOT_AVAILABLE_ITEM(HttpStatus.SERVICE_UNAVAILABLE, 4002, "대여할 수 있는 수량이 없습니다."),
    NOT_AVAILABLE_ITEM_UNIT(HttpStatus.SERVICE_UNAVAILABLE, 4003, "해당 물건은 현재 대여 불가능합니다."),
    AVAILABLE_QUANTITY_UNDERFLOW_EXCEPTION(HttpStatus.BAD_REQUEST, 4004, "이용 가능한 수량은 음수가 될 수 없습니다."),
    AVAILABLE_QUANTITY_OVERFLOW_EXCEPTION(HttpStatus.BAD_REQUEST, 4005, "이용 가능한 수량은 총 수량을 넘을 수 없습니다."),
    ITEM_UNIT_DO_NOT_BELONG_TO_ITEM(HttpStatus.BAD_REQUEST, 4006, "요청된 물건에 속하지 않은 고유번호가 존재합니다."),
    ITEM_STATUS_TRANSITION_EXCEPTION(HttpStatus.BAD_REQUEST, 4007, "물건의 대여 상태를 요청된 상태로 변경할 수 없습니다."),
    INVALID_ITEM(HttpStatus.INTERNAL_SERVER_ERROR, 4008, "물건 데이터가 잘못되었습니다."),
    INVALID_ITEM_UNIT(HttpStatus.INTERNAL_SERVER_ERROR, 4009, "아이템 유닛 데이터 잘못되었습니다."),
    ITEM_UNIT_REQUIRED_FOR_UNIT_TYPE(HttpStatus.BAD_REQUEST, 4010, "UNIT 타입 물건은 고유번호(ItemUnit)가 반드시 필요합니다."),
    ITEM_UNIT_NOT_ALLOWED_FOR_NON_UNIT_TYPE(HttpStatus.BAD_REQUEST, 4011, "Non Unit 타입 물건은 고유번호를 사용할 수 없습니다."),
    CANNOT_CONVERT_NON_UNIT_ITEM_WITH_UNAVAILABLE_QUANTITY_TO_UNIT(HttpStatus.BAD_REQUEST, 4012, "대여 불가능 수량이 있는 비유닛 물품은 유닛 물품으로 변경할 수 없습니다."),
    ITEM_PUBLIC_ID_GENERATE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 4013, "아이템 공개 ID 생성에 실패했습니다."),

    ITEM_DELETE_WITH_ACTIVE_RENTAL(HttpStatus.CONFLICT, 4014, "대여 요청이 진행 중이거나 대여 중인 물품은 삭제할 수 없습니다."),
    ITEM_UNIT_DELETE_WITH_ACTIVE_RENTAL(HttpStatus.CONFLICT, 4015, "대여 요청이 진행 중이거나 대여 중인 물품은 삭제할 수 없습니다."),
    DUPLICATE_ITEM_UNIT_LABEL(HttpStatus.BAD_REQUEST, 4016, "이미 사용 중인 이름입니다. 다른 이름을 입력해 주세요."),
    DELETED_ITEM_UNIT_LABEL(HttpStatus.BAD_REQUEST, 4017, "이전에 삭제한 물품과 같은 이름은 다시 사용할 수 없습니다. 다른 이름을 입력해 주세요."),
    DUPLICATE_ITEM_UNIT_ID_IN_REQUEST(HttpStatus.BAD_REQUEST, 4018, "한 요청에서 동일한 물품 고유번호를 중복으로 사용할 수 없습니다."),

    //4100: ItemBorrowerField Error
    TOO_MANY_ITEM_BORROWER_FIELD(HttpStatus.BAD_REQUEST, 4100, "대여 요청 입력 필드는 이름과 연락처를 제외하고 4개 이하여야 합니다."),

    //5000: Rental Error
    ILLEGAL_BORROWER_LABEL(HttpStatus.BAD_REQUEST, 5000, "대여자 라벨이 잘못되었습니다."),
    NOT_FOUND_RENTAL(HttpStatus.NOT_FOUND, 5001, "존재하지 않는 대여 정보입니다."),
    RENTAL_STATUS_TRANSITION_EXCEPTION(HttpStatus.BAD_REQUEST, 5002, "대여 상태를 요청된 상태로 변경할 수 없습니다."),
    INVALID_RENTAL_EXCEPTION(HttpStatus.INTERNAL_SERVER_ERROR, 5003, "대여 데이터가 잘못되었습니다."),
    RENTAL_DUE_DATE_UPDATE_EXCEPTION(HttpStatus.BAD_REQUEST, 5004, "반납 일자를 수정할 수 없는 상태입니다."),
    DO_NOT_SEND_OVERDUE_MESSAGE(HttpStatus.CONFLICT, 5005, "연체 문자를 보낼 수 없는 대여 상태입니다."),
    RENTAL_PUBLIC_ID_GENERATE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 5006, "대여 공개 ID 생성에 실패했습니다."),

    // 6000: Authentication Error
    INVALID_CREDENTIALS(HttpStatus.BAD_REQUEST, 6000, "이메일 또는 비밀번호가 올바르지 않습니다."),
    ACCOUNT_SUSPENDED(HttpStatus.FORBIDDEN, 6001, "정지된 계정입니다."),
    ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, 6002, "계정을 찾을 수 없습니다."),
    ACCOUNT_NOT_APPROVED(HttpStatus.NOT_FOUND, 6003, "계정이 비활성 상태입니다."),
    ACCOUNT_WITHDRAWN(HttpStatus.FORBIDDEN, 6004, "탈퇴한 계정입니다."),
    WITHDRAW_REASON_REQUIRED(HttpStatus.BAD_REQUEST, 6005, "탈퇴 사유를 하나 이상 선택해야 합니다."),
    WITHDRAW_OTHER_REASON_REQUIRED(HttpStatus.BAD_REQUEST, 6006, "기타 사유를 입력해야 합니다."),
    PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, 6007, "비밀번호가 일치하지 않습니다."),

    // 7000: Email Verification Error
    EMAIL_VERIFICATION_NOT_FOUND(HttpStatus.BAD_REQUEST, 7000, "인증 요청이 존재하지 않습니다."),
    EMAIL_VERIFICATION_CODE_MISMATCH(HttpStatus.BAD_REQUEST, 7001, "인증 코드가 올바르지 않습니다."),
    EMAIL_VERIFICATION_EXPIRED(HttpStatus.BAD_REQUEST, 7002, "인증 코드가 만료되었습니다."),
    EMAIL_ALREADY_VERIFIED(HttpStatus.BAD_REQUEST, 7003, "이미 인증이 완료되었습니다."),
    EMAIL_NOT_FOUND(HttpStatus.NOT_FOUND, 7004, "존재하지 않는 이메일입니다."),
    EMAIL_SAME_AS_CURRENT(HttpStatus.BAD_REQUEST, 7005, "현재 사용 중인 이메일입니다."),

    // 7100: Signup Email Verification Error
    SIGNUP_EMAIL_CODE_NOT_FOUND(HttpStatus.BAD_REQUEST, 7100, "회원가입 인증 요청이 존재하지 않습니다."),
    SIGNUP_EMAIL_CODE_MISMATCH(HttpStatus.BAD_REQUEST, 7101, "회원가입 인증 코드가 올바르지 않습니다."),
    SIGNUP_EMAIL_CODE_EXPIRED(HttpStatus.BAD_REQUEST, 7102, "회원가입 인증 코드가 만료되었습니다."),
    SIGNUP_EMAIL_CODE_ALREADY_USED(HttpStatus.BAD_REQUEST, 7103, "이미 사용된 회원가입 인증 코드입니다."),
    EMAIL_VERIFICATION_TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, 7104, "인증 코드는 60초 후 재요청 가능합니다."),

    // 7200: Signup Token Error
    SIGNUP_TOKEN_NOT_FOUND(HttpStatus.BAD_REQUEST, 7200, "회원가입 토큰이 존재하지 않습니다."),
    SIGNUP_TOKEN_INVALID(HttpStatus.BAD_REQUEST, 7201, "회원가입 토큰이 유효하지 않습니다."),
    SIGNUP_TOKEN_EXPIRED(HttpStatus.BAD_REQUEST, 7202, "회원가입 토큰이 만료되었습니다."),
    SIGNUP_TOKEN_ALREADY_USED(HttpStatus.BAD_REQUEST, 7203, "이미 사용된 회원가입 토큰입니다."),

    // 7300: Admin Code Error
    ADMIN_CODE_MISMATCH(HttpStatus.BAD_REQUEST, 7301, "관리자 코드가 일치하지 않습니다."),
    NOT_FOUND_ADMIN_CODE_VERIFICATION_TOKEN(HttpStatus.FORBIDDEN, 7302, "관리자 코드 인증 토큰이 존재하지 않습니다."),
    EXPIRED_ADMIN_CODE_VERIFICATION_TOKEN(HttpStatus.FORBIDDEN, 7303, "관리자 코드 인증 토큰이 만료되었습니다."),
    ADMIN_CODE_VERIFICATION_TOKEN_MISMATCH(HttpStatus.BAD_REQUEST, 7304, "관리자 코드 인증 토큰이 일치하지 않습니다."),
    ALREADY_USED_ADMIN_CODE_VERIFICATION_TOKEN(HttpStatus.FORBIDDEN, 7305, "이미 사용된 관리자 코드 인증 토큰입니다."),

    // 7400: Phone Verification Error
    TOO_MANY_PHONE_VERIFICATION_REQUEST(HttpStatus.TOO_MANY_REQUESTS, 7400, "핸드폰 번호 인증 요청이 너무 많습니다."),
    NOT_FOUND_PHONE_VERIFICATION(HttpStatus.NOT_FOUND, 7401, "핸드폰 번호 인증 객체가 없습니다."),
    PHONE_VERIFICATION_PURPOSE_MISMATCH(HttpStatus.BAD_REQUEST, 7402, "핸드폰 번호 인증 목적이 일치하지 않습니다."),
    EXPIRED_PHONE_VERIFICATION(HttpStatus.BAD_REQUEST, 7403, "핸드폰 번호 인증 시간이 만료되었습니다."),
    PHONE_VERIFICATION_CODE_MISMATCH(HttpStatus.BAD_REQUEST, 7404, "인증번호가 일치하지 않습니다."),
    NOT_FOUND_PHONE_VERIFICATION_TOKEN(HttpStatus.NOT_FOUND, 7405, "핸드폰 번호 인증 토큰이 없습니다."),
    PHONE_VERIFICATION_TOKEN_MISMATCH(HttpStatus.BAD_REQUEST, 7406, "인증 토큰이 일치하지 않습니다."),
    EXPIRED_PHONE_VERIFICATION_TOKEN(HttpStatus.BAD_REQUEST, 7407, "인증 토큰이 만료되었습니다."),

    TOO_MANY_PHONE_VERIFICATION_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS, 7408, "핸드폰 번호 인증 시도가 너무 많습니다."),

    // 7500: Borrow Email Verification Token Error
    BORROW_EMAIL_VERIFICATION_TOKEN_NOT_FOUND(HttpStatus.NOT_FOUND, 7500, "대여 이메일 인증 토큰이 없습니다."),
    BORROW_EMAIL_VERIFICATION_TOKEN_MISMATCH(HttpStatus.BAD_REQUEST, 7501, "대여 이메일 인증 토큰이 일치하지 않습니다."),
    BORROW_EMAIL_VERIFICATION_TOKEN_EXPIRED(HttpStatus.BAD_REQUEST, 7502, "대여 이메일 인증 토큰이 만료되었습니다."),

    // 8000: Password Reset Error
    PASSWORD_RESET_TOKEN_NOT_FOUND(HttpStatus.BAD_REQUEST, 8000, "비밀번호 재설정 토큰이 존재하지 않습니다."),
    PASSWORD_RESET_TOKEN_INVALID(HttpStatus.BAD_REQUEST, 8001, "비밀번호 재설정 토큰이 유효하지 않습니다."),
    PASSWORD_RESET_TOKEN_EXPIRED(HttpStatus.BAD_REQUEST, 8002, "비밀번호 재설정 토큰이 만료되었습니다."),
    PASSWORD_RESET_TOKEN_ALREADY_USED(HttpStatus.BAD_REQUEST, 8003, "이미 사용된 비밀번호 재설정 토큰입니다."),
    PASSWORD_RESET_PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, 8004, "비밀번호와 비밀번호 확인 값이 일치하지 않습니다."),
    PASSWORD_RESET_POLICY_VIOLATION(HttpStatus.BAD_REQUEST, 8005, "비밀번호 정책을 만족하지 않습니다."),

    // 8100: Password Verification Error
    PASSWORD_VERIFICATION_TOKEN_NOT_FOUND(HttpStatus.FORBIDDEN, 8100, "비밀번호 인증 토큰이 존재하지 않습니다."),
    PASSWORD_VERIFICATION_TOKEN_INVALID(HttpStatus.BAD_REQUEST, 8101, "비밀번호 인증 토큰이 유효하지 않습니다."),
    PASSWORD_VERIFICATION_TOKEN_EXPIRED(HttpStatus.FORBIDDEN, 8102, "비밀번호 인증 토큰이 만료되었습니다."),
    PASSWORD_VERIFICATION_TOKEN_ALREADY_USED(HttpStatus.FORBIDDEN, 8103, "이미 사용된 비밀번호 인증 토큰입니다."),
    PASSWORD_VERIFICATION_TOKEN_ALREADY_ISSUED(HttpStatus.TOO_MANY_REQUESTS, 8104, "이미 유효한 비밀번호 인증 토큰이 발급되었습니다."),

    // 9000: Return Event Error
    RETURN_EVENT_CAN_NOT_CREATE(HttpStatus.INTERNAL_SERVER_ERROR, 9000, "반납 이벤트를 생성할 수 없습니다."),

    // 10000: Borrower Error
    INVALID_PHONE_NUMBER_EXCEPTION(HttpStatus.BAD_REQUEST, 10000, "유효하지 않은 전화번호입니다."),
    BORROWER_CONTACT_NOT_FOUND(HttpStatus.BAD_REQUEST, 10001, "대여자 연락처가 없습니다."),

    // 11000: File Storage Error
    NOT_ALLOWED_IMAGE_CONTENT_TYPE(HttpStatus.BAD_REQUEST, 11000, "저장할 수 없는 이미지 컨텐츠 유형입니다."),
    NOT_FOUND_PROFILE_IMAGE(HttpStatus.NOT_FOUND, 11001, "ObjectKey 에 대한 이미지를 찾을 수 없습니다."),

    // 11100: S3 Storage Error
    S3_STORAGE_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, 11100, "S3 스토리지 오류입니다."),
    EXTENSION_MUST_NOT_BE_BLANK(HttpStatus.BAD_REQUEST, 11101, "저장할 이미지의 확장자가 없습니다."),
    UNSUPPORTED_EXTENSION(HttpStatus.BAD_REQUEST, 11102, "해당 확장자를 가진 이미지 저장이 불가합니다."),

    // 11200: BizMsg Infra Error
    BIZMSG_API_REQUEST_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 11200, "비즈엠 API 요청에 실패했습니다."),
    BIZMSG_API_EMPTY_RESPONSE(HttpStatus.INTERNAL_SERVER_ERROR, 11201, "비즈엠 API 응답이 비어 있습니다."),
    BIZMSG_SEND_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 11202, "비즈엠 알림톡 발송에 실패했습니다."),
    BIZMSG_TEMPLATE_INVALID(HttpStatus.INTERNAL_SERVER_ERROR, 11203, "비즈엠 알림톡 템플릿 정보가 올바르지 않습니다."),
    MESSAGE_SENDER_NOT_FOUND(HttpStatus.INTERNAL_SERVER_ERROR, 11204, "메시지 채널 발송기를 찾을 수 없습니다."),

    // 12000: Membership Error
    // 12100: Coupon Error
    NOT_FOUND_COUPON(HttpStatus.NOT_FOUND, 12100, "쿠폰을 찾을 수 없습니다."),
    NOT_AVAILABLE_COUPON(HttpStatus.CONFLICT, 12101, "이용 불가능한 쿠폰입니다."),
    ALREADY_REGISTERED_COUPON(HttpStatus.CONFLICT, 12102, "이미 등록한 쿠폰입니다." ),
    COUPON_CODE_GENERATE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 12103, "쿠폰 코드 생성에 실패했습니다."),
    COUPON_AVAILABLE_QUANTITY_OVERFLOW(HttpStatus.CONFLICT, 12104, "쿠폰 수량이 모두 소진되었습니다."),
    COUPON_OWNER_MISMATCH(HttpStatus.FORBIDDEN, 12105, "쿠폰 소유자와 로그인 사용자가 일치하지 않습니다."),
    INVALID_COUPON_EXPIRE_TIME(HttpStatus.BAD_REQUEST, 12106, "쿠폰 만료 시간이 시작 시간보다 빠를 수 없습니다."),

    // 12200: MembershipPass Error
    MEMBERSHIP_PASS_CONFLICT(HttpStatus.CONFLICT, 12200, "중복된 정보를 가진 이용권이 존재합니다."),
    DO_NOT_GET_COUPON_REGISTRATION(HttpStatus.BAD_REQUEST, 12201, "이용권에서 쿠폰 정보를 가져올 수 없습니다."),
    DO_NOT_GET_SUBSCRIPTION(HttpStatus.BAD_REQUEST, 12202, "이용권에서 구독 정보를 가져올 수 없습니다." ),
    DO_NOT_ACTIVE_MEMBERSHIP_PASS(HttpStatus.CONFLICT, 12203, "이용권을 활성화 할 수 없는 상태입니다."),
    DO_NOT_EXPIRE_MEMBERSHIP_PASS(HttpStatus.CONFLICT, 12204, "이용권을 만료시킬 수 없는 상태입니다."),
    NOT_FOUND_ACTIVE_PASS(HttpStatus.NOT_FOUND, 12205, "활성화된 패스를 찾을 수 없습니다."),

    // 12300: Subscription Error
    SUBSCRIPTION_OWNER_MISMATCH(HttpStatus.FORBIDDEN, 12300, "구독자와 로그인 사용자가 일치하지 않습니다."),
    INVALID_SUBSCRIPTION_PLAN(HttpStatus.INTERNAL_SERVER_ERROR, 12301, "알 수 없는 구독 플랜입니다."),
    ALREADY_SUBSCRIPTION_STARTED(HttpStatus.CONFLICT, 12302, "이미 구독 중입니다."),
    NOT_FOUND_ACTIVE_SUBSCRIPTION(HttpStatus.NOT_FOUND, 12303, "활성화된 구독 정보를 찾을 수 없습니다."),
    SUBSCRIPTION_STATUS_CONFLICT(HttpStatus.CONFLICT, 12304, "구독 상태를 전환할 수 없습니다."),
    NOT_FOUND_SUBSCRIPTION(HttpStatus.NOT_FOUND, 12305, "유효한 구독 정보를 찾을 수 없습니다."),
    ALREADY_SAME_SUBSCRIPTION_PLAN(HttpStatus.CONFLICT, 12306, "이미 동일한 플랜을 사용중입니다."),

    // 12400: Payment Error
    PAYMENT_FAILED(HttpStatus.PAYMENT_REQUIRED, 12400, "결제가 실패했습니다."),
    PAYMENT_TOKEN_ISSUE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 12401, "결제 인증 토큰 발급에 실패했습니다."),
    PAYMENT_RESERVATION_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 12402, "결제 예약에 실패했습니다."),
    PAYMENT_STATUS_TRANSITION_EXCEPTION(HttpStatus.BAD_REQUEST, 12403, "결제 상태를 요청된 상태로 변경할 수 없습니다."),
    NOT_FOUND_SCHEDULED_PAYMENT(HttpStatus.NOT_FOUND, 12404, "예약된 결제를 찾을 수 없습니다."),
    DO_NOT_GET_PAYMENT(HttpStatus.CONFLICT, 12405, "연결된 결제 내역을 가져올 수 없습니다."),
    // 12500: Payment Method Error
    NOT_DELETABLE_DEFAULT_PAYMENT_METHOD(HttpStatus.BAD_REQUEST, 12505, "기본 결제수단은 삭제할 수 없습니다."),

    // 13000: Locker Zone Error
    INVALID_LOCKER_ZONE_VALUE(HttpStatus.BAD_REQUEST, 13000, "사물함 구역 정보가 올바르지 않습니다."),
    LOCKER_ZONE_NOT_FOUND(HttpStatus.NOT_FOUND, 13001, "사물함 구역을 찾을 수 없습니다."),
    DUPLICATE_LOCKER_ZONE_NAME(HttpStatus.CONFLICT, 13002, "이미 사용된 사물함 구역 이름입니다."),
    INVALID_LOCKER_ZONE_ORDER(HttpStatus.BAD_REQUEST, 13004, "해당 기관의 모든 구역을 중복 없이 지정해야 합니다."),
    LOCKER_ACTIVE_RENTAL_EXISTS(HttpStatus.CONFLICT, 13005, "진행 중인 대여가 있어 사물함 배치를 변경할 수 없습니다."),
    LOCKER_ZONE_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, 13006, "생성 가능한 사물함 구역의 최대 개수를 초과했습니다."),

    // 13100: Locker Error
    INVALID_LOCKER_VALUE(HttpStatus.BAD_REQUEST, 13100, "사물함 정보가 올바르지 않습니다."),
    LOCKER_NOT_FOUND(HttpStatus.NOT_FOUND, 13101, "사물함을 찾을 수 없습니다."),
    INVALID_LOCKER_COMBINATION(HttpStatus.BAD_REQUEST, 13102, "같은 구역의 인접한 사물함 두 개를 직사각형으로만 병합할 수 있습니다."),

    DUPLICATE_LOCKER_LABEL(HttpStatus.CONFLICT, 13103, "같은 구역에서 이미 사용된 사물함 라벨입니다."),
    LOCKER_ALREADY_ENABLED(HttpStatus.CONFLICT, 13104, "이미 활성화된 사물함입니다."),
    LOCKER_ALREADY_DISABLED(HttpStatus.CONFLICT, 13105, "이미 비활성화된 사물함입니다."),
    LOCKER_DISABLED(HttpStatus.CONFLICT, 13106, "비활성화된 사물함은 대여 가능 여부를 변경할 수 없습니다."),
    LOCKER_RENTAL_ENABLE_NOT_ALLOWED(HttpStatus.CONFLICT, 13107, "대여 불가 상태의 사물함만 대여 가능 상태로 변경할 수 있습니다."),
    LOCKER_RENTAL_ALREADY_DISABLED(HttpStatus.CONFLICT, 13108, "이미 대여 불가 상태인 사물함입니다."),
    LOCKER_OWNER_MISMATCH(HttpStatus.UNAUTHORIZED, 13109,"사물함 접근에 대한 권한이 없습니다."),
    LOCKER_NOT_ADJACENT(HttpStatus.BAD_REQUEST, 13110, "상하좌우로 인접한 사물함만 병합할 수 있습니다."),
    LOCKER_COMBINED_ENABLE_NOT_ALLOWED(HttpStatus.CONFLICT, 13111, "병합된 구성원 사물함은 개별적으로 활성화할 수 없습니다."),
    LOCKER_NOT_REPRESENTATIVE(HttpStatus.CONFLICT, 13112, "병합할 부모 사물함은 대표 사물함이어야 합니다."),
    LOCKER_SELF_COMBINATION_NOT_ALLOWED(HttpStatus.BAD_REQUEST, 13113, "사물함은 자기 자신과 병합할 수 없습니다."),

    // 13200: Locker Rental Error
    INVALID_LOCKER_RENTAL_VALUE(HttpStatus.BAD_REQUEST, 13200, "사물함 대여 정보가 올바르지 않습니다."),
    LOCKER_RENTAL_STATUS_TRANSITION_EXCEPTION(HttpStatus.CONFLICT, 13201, "사물함 대여 상태를 전환할 수 없습니다."),
    LOCKER_RENTAL_NOT_FOUND(HttpStatus.NOT_FOUND, 13202, "사물함 대여 정보를 찾을 수 없습니다."),
    LOCKER_RENTAL_UNAVAILABLE(HttpStatus.CONFLICT, 13203, "현재 신청할 수 없는 사물함입니다."),
    LOCKER_BORROWER_MISMATCH(HttpStatus.FORBIDDEN, 13204, "대여자 확인 정보가 일치하지 않습니다."),
    LOCKER_TERMS_NOT_AGREED(HttpStatus.BAD_REQUEST, 13205, "현재 유의사항에 동의해야 합니다."),

    // 13300: Locker Policy Error
    INVALID_LOCKER_POLICY_VALUE(HttpStatus.BAD_REQUEST, 13300, "사물함 정책 정보가 올바르지 않습니다."),
    LOCKER_POLICY_NOT_FOUND(HttpStatus.NOT_FOUND, 13301, "사물함 정책 정보가 없습니다."),

    // 13400: Locker Borrower Field Error
    INVALID_LOCKER_BORROWER_FIELD_VALUE(HttpStatus.BAD_REQUEST, 13400, "사물함 대여자 필드 정보가 올바르지 않습니다."),
    ILLEGAL_LOCKER_BORROWER_LABEL(HttpStatus.BAD_REQUEST, 13401, "대여자 입력 필드 정보가 올바르지 않습니다."),

    // 13500: Locker Rental Extension Error
    INVALID_LOCKER_RENTAL_EXTENSION_VALUE(HttpStatus.BAD_REQUEST, 13500, "사물함 대여 연장 정보가 올바르지 않습니다."),
    LOCKER_RENTAL_EXTENSION_LIMIT_EXCEEDED(HttpStatus.CONFLICT, 13501, "사물함 대여 연장 최대 횟수를 초과했습니다."),
    LOCKER_RENTAL_EXTENSION_STATUS_TRANSITION_EXCEPTION(HttpStatus.CONFLICT, 13502, "사물함 대여 연장에 대한 상태를 전환할 수 없습니다."),
    LOCKER_RENTAL_EXTENSION_NOT_FOUND(HttpStatus.NOT_FOUND, 13503, "사물함 대여 연장 정보가 없습니다."),
    LOCKER_RENTAL_EXTENSION_ALREADY_REQUESTED(HttpStatus.CONFLICT, 13504, "처리 대기 중인 연장 신청이 있습니다."),
    ;

    private final HttpStatus httpStatus;
    private final Integer code;
    private final String message;

    ErrorCode(HttpStatus httpStatus, Integer code, String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }
}
