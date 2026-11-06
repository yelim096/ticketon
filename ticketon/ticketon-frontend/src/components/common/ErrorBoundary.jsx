import { Component } from 'react';
import { useLocation } from 'react-router-dom';
import ErrorPage from './ErrorPage';

/*
화면 코드에서 예외가 나면 하얀 빈 화면 대신 에러 화면(crash)을 보여 준다.
- MainLayout · AdminLayout 의 <Outlet /> 을 감싸서 헤더·사이드바는 그대로 두고 본문만 바꾼다.
- AppRouter 에서 <Routes> 전체도 한 번 더 감싼다 (헤더 등 레이아웃에서 난 예외용).
- 주소가 바뀌면(다른 메뉴로 이동) 자동으로 원래 화면으로 돌아간다.
- '다시 시도'는 페이지 새로고침 없이 오류 상태만 지우고 같은 화면을 다시 그린다.
- API 오류(axios)는 여기서 잡지 않는다 — 각 화면이 문구나 ErrorPage 로 안내한다.
<ErrorBoundary><Outlet /></ErrorBoundary>
<ErrorBoundary admin><Outlet /></ErrorBoundary>
*/
export default function ErrorBoundary({ admin = false, children }) {
  const { pathname } = useLocation();
  // key 로 통째로 다시 만들지 않고, 주소가 바뀌면 오류 상태만 지운다 (전체를 감쌀 때 헤더가 매번 다시 그려지지 않게)
  return (
    <Boundary pathname={pathname} admin={admin}>
      {children}
    </Boundary>
  );
}

class Boundary extends Component {
  constructor(props) {
    super(props);
    this.state = { error: null };
  }

  static getDerivedStateFromError(error) {
    return { error };
  }

  componentDidUpdate(prevProps) {
    if (this.state.error && prevProps.pathname !== this.props.pathname) {
      this.setState({ error: null });
    }
  }

  componentDidCatch(error, info) {
    console.error('[화면 오류]', error, info?.componentStack);
  }

  render() {
    if (this.state.error) {
      return (
        <ErrorPage
          status="crash"
          admin={this.props.admin}
          onRetry={() => this.setState({ error: null })}
        />
      );
    }
    return this.props.children;
  }
}
