import { Routes, Route, Link, Navigate } from "react-router-dom";
import { useAuth } from "./api/store";
import { logout as serverLogout, errorText } from "./api/api";
import Login from "./pages/auth/Login";
import Signup from "./pages/auth/Signup";
import MyPage from "./pages/member/MyPage";
import MemberEdit from "./pages/member/MemberEdit";

/*
라우팅
/                         홈 (공연 목록 담당자가 교체)
/signup                   회원가입
/login                    일반 회원 로그인
/admin/login              관리자 로그인                     <Login admin />
/mypage                   마이페이지 (USER)
/mypage/edit              회원정보 수정 (USER)
/admin/members            회원 관리 목록 (ADMIN)            <MyPage admin />
/admin/members/:memberId  회원 상세 / 수정 (ADMIN)          <MemberEdit admin />
다른 담당자의 페이지는 <Routes> 안에 Route 를 추가한다.
*/
export default function App() {
    const user = useAuth((s) => s.user);
    const logout = async () => {
        try { await serverLogout(); } catch (e) { alert(errorText(e)); }
    };

    return (
        <>
            <header>
                <Link className="brand" to="/">
                    Ticket<span>On</span>
                </Link>
                <nav>
                    <Link to="/">홈</Link>
                    {user ? (
                        <>
                            <span className="nav-user">{user.nickname} 님</span>
                            {user.role === "ADMIN" ? (
                                <Link to="/admin/members">회원 관리</Link>
                            ) : (
                                <>
                                    <Link to="/mypage">마이페이지</Link>
                                    <Link to="/mypage/edit">회원정보 수정</Link>
                                </>
                            )}
                            <button className="nav-button" onClick={logout}>
                                로그아웃
                            </button>
                        </>
                    ) : (
                        <>
                            <Link to="/signup">회원가입</Link>
                            <Link to="/login">로그인</Link>
                            <Link to="/admin/login">관리자 로그인</Link>
                        </>
                    )}
                </nav>
            </header>
            <main>
                <Routes>
                    <Route path="/" element={<Home />} />
                    <Route path="/signup" element={<Signup />} />
                    <Route path="/login" element={<Login key="login" />} />
                    <Route path="/admin/login" element={<Login key="admin" admin />} />
                    <Route
                        path="/mypage"
                        element={
                            <Guard role="USER">
                                <MyPage />
                            </Guard>
                        }
                    />
                    <Route
                        path="/mypage/edit"
                        element={
                            <Guard role="USER">
                                <MemberEdit />
                            </Guard>
                        }
                    />
                    <Route
                        path="/admin/members"
                        element={
                            <Guard role="ADMIN">
                                <MyPage admin />
                            </Guard>
                        }
                    />
                    <Route
                        path="/admin/members/:memberId"
                        element={
                            <Guard role="ADMIN">
                                <MemberEdit admin />
                            </Guard>
                        }
                    />
                    <Route path="*" element={<Navigate to="/" replace />} />
                </Routes>
            </main>
            <footer>TicketOn · 공연·전시 티켓 예매</footer>
        </>
    );
}

/*
로그인·권한 확인 후 children 을 보여준다.
role="USER" children=<MyPage />
- 로그인 전 → 로그인 화면 (관리자 페이지면 관리자 로그인)
- 권한이 다르면 → 홈
*/
function Guard({ role, children }) {
    const user = useAuth((s) => s.user);
    return !user ? (
        <Navigate to={role === "ADMIN" ? "/admin/login" : "/login"} replace />
    ) : user.role !== role ? (
        <Navigate to="/" replace />
    ) : (
        children
    );
}

/* 메인 페이지 자리 (공연 목록 담당자가 교체) */
function Home() {
    const user = useAuth((s) => s.user);
    return (
        <section className="hero">
            <span className="badge">TICKETON</span>
            <h1>
                {user ? `${user.nickname} 님, 반갑습니다.` : "공연·전시 티켓,"}
                <br />
                한곳에서 예매하세요.
            </h1>
            {!user && (
                <div className="actions">
                    <Link className="button" to="/signup">
                        회원가입
                    </Link>
                    <Link className="button secondary" to="/login">
                        로그인
                    </Link>
                </div>
            )}
        </section>
    );
}
