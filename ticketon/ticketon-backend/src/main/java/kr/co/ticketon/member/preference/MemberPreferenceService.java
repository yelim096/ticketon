package kr.co.ticketon.member.preference;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.dto.MemberPreferenceDto;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

/**
 * 선호 장르 조회·저장. 저장은 "전체 교체" 방식 (선택한 목록을 그대로 덮어쓴다).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberPreferenceService {

    public static final int MAX_CATEGORIES = 10;

    private final MemberPreferenceRepository preferenceRepository;
    private final MemberRepository memberRepository;

    public List<MemberPreferenceDto> getPreferences(Long memberId) {
        return preferenceRepository.findAllByMemberId(memberId).stream()
                .map(MemberPreferenceDto::from)
                .toList();
    }

    /**
     * @param requests 각 요소의 category 만 사용 (memberId 등 다른 필드는 무시)
     */
    @Transactional
    public List<MemberPreferenceDto> replacePreferences(Long memberId, List<MemberPreferenceDto> requests) {
        Member member = memberRepository.findById(memberId)
                .filter(Member::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        List<String> categories = requests.stream()
                .map(request -> request.getCategory().trim().toUpperCase(Locale.ROOT))
                .distinct() // 순서 유지하며 중복 제거
                .toList();

        if (categories.size() > MAX_CATEGORIES) {
            throw BusinessException.withArgs(ErrorCode.PREFERENCE_LIMIT_EXCEEDED, MAX_CATEGORIES);
        }

        preferenceRepository.deleteAllByMemberId(memberId);
        return preferenceRepository.saveAll(categories.stream()
                        .map(category -> new MemberPreference(member, category))
                        .toList())
                .stream()
                .map(MemberPreferenceDto::from)
                .toList();
    }

    @Transactional
    public void deleteAll(Long memberId) {
        preferenceRepository.deleteAllByMemberId(memberId);
    }
}
