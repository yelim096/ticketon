package kr.co.ticketon.member.repository;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Member;

/** 휴대폰 번호 중복 가입 막기 (이메일과 같은 규칙) */
class MemberRepositoryPhoneCheckTest {

    private final MemberRepository repository = mock(MemberRepository.class, CALLS_REAL_METHODS);

    @Test
    void unusedPhoneIsAvailable() {
        doReturn(List.of()).when(repository).findAllByPhone("01012345678");
        assertDoesNotThrow(() -> repository.checkPhoneAvailable("01012345678"));
    }

    @Test
    void phoneOfActiveMemberIsRejected() {
        doReturn(List.of(member(false))).when(repository).findAllByPhone("01012345678");
        BusinessException e = assertThrows(BusinessException.class, () -> repository.checkPhoneAvailable("01012345678"));
        assertEquals(ErrorCode.DUPLICATE_PHONE, e.getErrorCode());
    }

    @Test
    void phoneOfWithdrawnMemberInRetentionIsRejectedWithGuide() {
        doReturn(List.of(member(true))).when(repository).findAllByPhone("01012345678");
        BusinessException e = assertThrows(BusinessException.class, () -> repository.checkPhoneAvailable("01012345678"));
        assertEquals(ErrorCode.WITHDRAWN_PHONE_RETAINED, e.getErrorCode());
    }

    private Member member(boolean withdrawn) {
        Member member = Member.create("fan1", null, "{noop}x", "팬1", "01012345678");
        if (withdrawn) {
            member.withdraw(LocalDateTime.now());
        }
        return member;
    }
}
