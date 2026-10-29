import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { getNotice } from '../../services/supportService';
import { errorText } from '../../api/api';
import './NoticeDetail.css';

// '2026-10-26T10:25:00' → '2026.10.26 10:25'
const formatDateTime = (v) => (v ? `${v.slice(0, 10).replaceAll('-', '.')} ${v.slice(11, 16)}` : '-');

/*
공지사항 상세 (로그인 불필요). 볼 때마다 조회수 +1 (서버에서)
- 없는 공지이거나 숨긴 공지면 서버가 404 NOTICE_NOT_FOUND → 안내 문구
※ 사용자 화면 CSS 는 통합 후 진행 → 지금은 기능 코드만
*/
export default function NoticeDetail() {
  const { id } = useParams();
  const [notice, setNotice] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    const load = async () => {
      try {
        setLoading(true);
        setError('');
        setNotice(await getNotice(id));
      } catch (e) {
        setError(errorText(e));
      } finally {
        setLoading(false);
      }
    };
    load();
  }, [id]);

  if (loading) return <p>불러오는 중...</p>;

  if (error) {
    return (
      <section className="notice-detail">
        <p>{error}</p>
        <Link to="/support/notices">목록으로</Link>
      </section>
    );
  }

  return (
    <section className="notice-detail">
      <h1>
        {notice.pinned && <span className="notice-pinned">[공지] </span>}
        {notice.title}
      </h1>
      <p className="notice-meta">
        {notice.writer} · {formatDateTime(notice.createdAt)} · 조회 {notice.viewCount.toLocaleString()}
      </p>

      {/* 관리자가 입력한 줄바꿈을 그대로 보여주기 위해 pre-line 사용 (FAQ와 같은 방식) */}
      <div className="notice-content" style={{ whiteSpace: 'pre-line' }}>
        {notice.content}
      </div>

      <Link to="/support/notices">목록으로</Link>
    </section>
  );
}