-- 통합 테스트(Testcontainers MariaDB 10.11)용 스키마. 운영·개발 DB 에는 실행하지 않는다.
-- 출처: ticketon_데이터포함.sql 덤프(2026-11-10)의 CREATE TABLE. Member·RefreshToken·Verification 엔티티의 @Column 과 대조함 (빠진 컬럼 없음)
-- 덤프와 다른 점: login_id·email 중복 UNIQUE 는 운영에서 지웠으므로 뺐다 (sql/2026-12-auth-indexes.sql 4번)
-- 2026-12 인덱스는 여기에 적지 않고 sql/2026-12-auth-indexes.sql 을 이어서 실행한다 (MariaDbContainerSupport)
SET NAMES utf8mb4;

CREATE TABLE `member` (
  `member_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '회원 고유 ID',
  `login_id` varchar(255) NOT NULL COMMENT '아이디',
  `email` varchar(255) DEFAULT NULL COMMENT '이메일',
  `password` varchar(255) NOT NULL COMMENT '암호화된 비밀번호(BCrypt 해시)',
  `nickname` varchar(50) NOT NULL COMMENT '회원 닉네임(헤더 표시용)',
  `phone` varchar(20) DEFAULT NULL COMMENT '회원 전화번호',
  `zip_code` varchar(10) DEFAULT NULL COMMENT '우편번호',
  `address` varchar(200) DEFAULT NULL COMMENT '기본 주소',
  `address_detail` varchar(100) DEFAULT NULL COMMENT '상세 주소',
  `marketing_agreed_at` datetime(3) DEFAULT NULL COMMENT '마케팅 정보 수신 동의 일시 (NULL = 미동의)',
  `dormant_at` datetime(3) DEFAULT NULL COMMENT '휴면 전환 일시',
  `role` varchar(20) NOT NULL DEFAULT 'USER' COMMENT '회원 권한(USER: 일반 회원, ADMIN: 관리자)',
  `status` varchar(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '회원 상태(ACTIVE: 정상, WITHDRAWN: 탈퇴, SUSPENDED: 정지 등)',
  `status_changed_at` datetime(3) DEFAULT NULL COMMENT '관리자가 마지막으로 상태를 바꾼 시각',
  `status_changed_by` varchar(50) DEFAULT NULL COMMENT '상태를 바꾼 관리자 아이디',
  `point_balance` bigint(20) NOT NULL DEFAULT 0 COMMENT '현재 보유 포인트 잔액',
  `last_login_at` datetime(3) DEFAULT NULL COMMENT '마지막 로그인 일시',
  `withdrawn_at` datetime(3) DEFAULT NULL COMMENT '회원 탈퇴 일시',
  `created_at` datetime(3) NOT NULL DEFAULT current_timestamp(3) COMMENT '회원 가입 일시',
  `updated_at` datetime(3) NOT NULL DEFAULT current_timestamp(3) ON UPDATE current_timestamp(3) COMMENT '회원 정보 최종 수정 일시',
  `terms_agreed_at` datetime(3) DEFAULT NULL COMMENT '이용약관 동의 일시',
  `privacy_agreed_at` datetime(3) DEFAULT NULL COMMENT '개인정보 수집·이용 동의 일시',
  `age_confirmed_at` datetime(3) DEFAULT NULL COMMENT '만 14세 이상 확인 일시',
  PRIMARY KEY (`member_id`),
  UNIQUE KEY `uq_membr_login_id` (`login_id`),
  UNIQUE KEY `uq_member_email` (`email`),
  KEY `idx_member_status_last_login` (`status`,`last_login_at`),
  CONSTRAINT `chk_member_role` CHECK (`role` in ('USER','ADMIN')),
  CONSTRAINT `chk_member_status` CHECK (`status` in ('ACTIVE','WITHDRAWN','SUSPENDED','DORMANT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='회원 기본 정보 및 권한 관리';

-- fk_refresh_token_member 인덱스와 FK 는 지우지 않는다: 로그인 데드락이 이 인덱스의 간격 잠금에서 생긴다 (LoginDeadlockTest)
CREATE TABLE `refresh_token` (
  `refresh_token_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '리프레시 토큰 고유 ID',
  `member_id` bigint(20) NOT NULL COMMENT '토큰 소유 회원 ID',
  `token_value` varchar(500) NOT NULL COMMENT '리프레시 토큰 값 또는 토큰 해시',
  `expires_at` datetime(3) NOT NULL COMMENT '리프레시 토큰 만료 일시',
  `created_at` datetime(3) NOT NULL DEFAULT current_timestamp(3) COMMENT '리프레시 토큰 발급 일시',
  PRIMARY KEY (`refresh_token_id`),
  UNIQUE KEY `token_value` (`token_value`),
  KEY `fk_refresh_token_member` (`member_id`),
  CONSTRAINT `fk_refresh_token_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`member_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='회원 리프레시 토큰 및 로그인 유지 관리';

CREATE TABLE `verification` (
  `verification_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '인증 고유 ID',
  `verification_type` varchar(20) NOT NULL COMMENT '인증 종류(EMAIL: 이메일, SMS: 문자)',
  `verification_target` varchar(255) NOT NULL COMMENT '인증 대상(이메일 주소 또는 휴대전화 번호)',
  `verification_code` varchar(255) NOT NULL COMMENT '인증번호 또는 인증번호 해시값',
  `expires_at` datetime(3) NOT NULL COMMENT '인증번호 만료 일시',
  `verified_at` datetime(3) DEFAULT NULL COMMENT '인증 성공 일시(NULL: 미인증)',
  `attempt_count` int(11) NOT NULL DEFAULT 0 COMMENT '인증번호 검증 실패 횟수',
  `resend_count` int(11) NOT NULL DEFAULT 0 COMMENT '인증번호 재전송 횟수',
  `created_at` datetime(3) NOT NULL DEFAULT current_timestamp(3) COMMENT '인증번호 발급 일시',
  PRIMARY KEY (`verification_id`),
  KEY `idx_verification_target` (`verification_type`,`verification_target`),
  KEY `idx_verification_expires` (`expires_at`),
  CONSTRAINT `chk_verification_type` CHECK (`verification_type` in ('EMAIL','SMS')),
  CONSTRAINT `chk_verification_attempt` CHECK (`attempt_count` >= 0),
  CONSTRAINT `chk_verification_resend` CHECK (`resend_count` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- point_history 가 참조하므로 함께 만든다. 덤프와 다른 점: fk_booking_schedule 은 뺐다 (공연·공연장 테이블까지 필요해져서)
CREATE TABLE `booking` (
  `booking_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '예약 ID',
  `booking_number` varchar(50) NOT NULL COMMENT '예약 번호',
  `member_id` bigint(20) NOT NULL COMMENT '회원 ID',
  `schedule_id` bigint(20) NOT NULL COMMENT '공연 일정 ID',
  `status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '예약 상태',
  `payment_due_at` datetime(3) DEFAULT NULL COMMENT '결제 기한 일시',
  `total_amount` decimal(12,0) NOT NULL COMMENT '총 예매 금액 (할인 전)',
  `coupon_discount` decimal(12,0) NOT NULL DEFAULT 0 COMMENT '쿠폰 할인 금액',
  `point_used` decimal(12,0) NOT NULL DEFAULT 0 COMMENT '사용 포인트',
  `final_amount` decimal(12,0) NOT NULL COMMENT '최종 결제 금액 (총 금액 - 할인 - 포인트)',
  `cancelled_by` varchar(20) DEFAULT NULL COMMENT '취소 주체',
  `cancel_fee` decimal(12,0) NOT NULL DEFAULT 0 COMMENT '취소 수수료',
  `cancelled_at` datetime(3) DEFAULT NULL COMMENT '예약 취소 일시',
  `created_at` datetime(3) NOT NULL COMMENT '생성 일시',
  `updated_at` datetime(3) NOT NULL COMMENT '수정 일시',
  PRIMARY KEY (`booking_id`),
  UNIQUE KEY `booking_number` (`booking_number`),
  KEY `fk_booking_schedule` (`schedule_id`),
  KEY `idx_booking_member` (`member_id`,`created_at`),
  CONSTRAINT `fk_booking_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `point_history` (
  `point_history_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `member_id` bigint(20) NOT NULL,
  `booking_id` bigint(20) DEFAULT NULL,
  `type` varchar(20) NOT NULL,
  `amount` bigint(20) NOT NULL,
  `balance_after` bigint(20) NOT NULL,
  `description` varchar(300) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT current_timestamp(3),
  PRIMARY KEY (`point_history_id`),
  KEY `fk_point_history_booking` (`booking_id`),
  KEY `idx_point_history_member` (`member_id`,`created_at`),
  CONSTRAINT `fk_point_history_booking` FOREIGN KEY (`booking_id`) REFERENCES `booking` (`booking_id`),
  CONSTRAINT `fk_point_history_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
