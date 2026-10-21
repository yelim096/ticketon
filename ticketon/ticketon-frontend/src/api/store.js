import { create } from "zustand";

// JWT는 HttpOnly 쿠키에 보관하므로 자바스크립트가 볼 수 없다.
// 화면은 user(로그인한 회원 정보) 유무로 로그인 여부를 판단하고, 새로고침 시 refresh로 user를 복원한다. (main.jsx)
export const useAuth = create((set) => ({
    user: null,
    /*
    user(MemberDto) 예시:
    {
        memberId: 1, email: "hong@test.com", nickname: "홍길동", phone: "01012345678",
        role: "USER", status: "ACTIVE", pointBalance: 0,
        lastLoginAt: "2026-10-20T16:00:00", createdAt: "...", updatedAt: "..."
    }
    */
    login: (user) =>
        set({
            user,
        }),
    update: (user) =>
        set({
            user,
        }),
    logout: () =>
        set({
            user: null,
        }),
}));
