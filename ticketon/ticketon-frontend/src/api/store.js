import { create } from "zustand";

// JWT는 HttpOnly 쿠키에 보관하므로 자바스크립트가 볼 수 없다.
// 화면은 user(로그인한 회원 정보) 유무로 로그인 여부를 판단하고, 새로고침 시 refresh로 user를 복원한다. (main.jsx)
export const useAuth = create((set) => ({
    user: null,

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
