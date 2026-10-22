import React, { useState, useEffect } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { performanceService } from '../../services/performanceService';
import PerformanceCard from '../../components/performance/PerformanceCard';
import './Performance.css';

const USE_MOCK = import.meta.env.VITE_USE_MOCK === 'true';

export default function PerformanceList() {
  const [searchParams] = useSearchParams();
  const [performances, setPerformances] = useState([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(true);
  const [sort, setSort] = useState('latest');

  const genreQuery = searchParams.get('genre') || '';
  const searchQuery = searchParams.get('q') || '';

  useEffect(() => {
    setPerformances([]);
    setPage(0);
    loadPerformances(0, true);
  }, [genreQuery, searchQuery, sort]);

  const loadPerformances = async (pageNum, isReset = false) => {
    try {
      const data = await performanceService.getPerformances({
        genre: genreQuery,
        q: searchQuery,
        sort: sort,
        page: pageNum,
        size: 10,
      });

      const newContent = data.content || [];
      setPerformances((prev) => (isReset ? newContent : [...prev, ...newContent]));
      setHasMore(!data.last);
    } catch (error) {
      console.error('공연 목록 조회 실패:', error);
    }
  };

  const handleMore = () => {
    const nextPage = page + 1;
    setPage(nextPage);
    loadPerformances(nextPage, false);
  };

  return (
    <div className="performance-list-page">
      <h1 className="page-title">{genreQuery ? `${genreQuery} 공연` : '전체 공연'}</h1>

      {searchQuery && (
        <p className="search-result-info">
          "<strong>{searchQuery}</strong>" 검색 결과입니다.
        </p>
      )}

      <div className="filter-sort-bar">
        <select
          className="sort-select"
          value={sort}
          onChange={(e) => setSort(e.target.value)}
        >
          <option value="latest">최신 등록순</option>
          <option value="imminent">공연 임박순</option>
          <option value="priceAsc">낮은 가격순</option>
        </select>
      </div>

      <div className="poster-grid five-cols">
        {performances.map((item) => (
          <PerformanceCard
            key={item.performanceId}
            id={item.performanceId}
            title={item.title}
            posterUrl={item.poster || item.posterUrl} // 👈 수정: item.poster 값을 posterUrl prop으로 확실하게 전달!
            startDate={item.startDate}
            endDate={item.endDate}
            venueName={item.venueName || item.venue?.name || '공연장 정보 없음'}
          />
        ))}
      </div>

      {USE_MOCK && (
        <div className="more-button-wrapper">
          <Link className="btn-more-pill" to="/payments/101">결제·티켓 테스트 화면 열기</Link>
        </div>
      )}

      {hasMore && performances.length > 0 && (
        <div className="more-button-wrapper">
          <button className="btn-more-pill" onClick={handleMore}>
            더보기
          </button>
        </div>
      )}
    </div>
  );
}
