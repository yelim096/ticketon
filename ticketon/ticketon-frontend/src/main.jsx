import React from 'react';
import ReactDOM from 'react-dom/client';
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import App from "./App";
import { refresh } from "./api/api";
import './styles/reset.css';
import './styles/common.css';

// 화면을 그리기 전에 쿠키로 로그인 상태를 복원한다. (로그인 전이면 401 → 비로그인 상태로 시작)
try {
    await refresh();
} catch (e) {
    // 401 = 로그인 전 (정상). 그 밖의 오류는 서버 연결·설정 문제
    if (e.response?.status !== 401) console.error("로그인 복원 실패:", e.message, e);
}

createRoot(document.getElementById("root")).render(
    <BrowserRouter>
        <App />
    </BrowserRouter>
);
