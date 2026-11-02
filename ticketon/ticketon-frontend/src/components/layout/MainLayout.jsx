import { Outlet } from 'react-router-dom';
import Header from './Header';
import Footer from './Footer';
import ErrorBoundary from '../common/ErrorBoundary';
import './Layout.css';

export default function MainLayout() {
  return (
    <div className="app-container">
      <Header />
      <main className="main-content">
        {/* 화면 코드 오류가 나도 헤더·푸터는 두고 본문만 에러 화면으로 */}
        <ErrorBoundary>
          <Outlet />
        </ErrorBoundary>
      </main>
      <Footer />
    </div>
  );
}