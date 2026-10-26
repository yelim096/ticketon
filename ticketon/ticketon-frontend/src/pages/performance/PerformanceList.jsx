
import React, { useState, useEffect } from 'react';
import { useSearchParams } from 'react-router-dom';
import { performanceService } from '../../services/performanceService';
import PerformanceCard from '../../components/performance/PerformanceCard';
import './Performance.css';

export default function PerformanceList() {
  const [searchParams] = useSearchParams();

  const [performances, setPerformances] = useState([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(true);
  const [sort, setSort] = useState('latest');
  const [region, setRegion] = useState('');
  const [loading, setLoading] = useState(false);

  const genreQuery = searchParams.get('genre') || '';
  const searchQuery = searchParams.get('q') || '';

  useEffect(() => {
    let cancelled = false;

    const loadPerformances = async () => {
      setLoading(true);
      setPerformances([]);
      setPage(0);
      setHasMore(true);

      try {
        const data = await performanceService.getPerformances({
          genre: genreQuery,
          q: searchQuery,
          region: region || undefined,
          sort,
          page: 0,
          size: 10,
        });

        if (cancelled) return;

        const content = Array.isArray(data?.content) ? data.content : [];

        setPerformances(content);
        setHasMore(data?.last === false);
      } catch (error) {
        if (!cancelled) {
          console.error('공연 목록 조회 실패:', error);
          setPerformances([]);
          setHasMore(false);
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    loadPerformances();

    return () => {
      cancelled = true;
    };
  }, [genreQuery, searchQuery, sort, region]);

  const handleMore = async () => {
    if (loading || !hasMore) return;

    const nextPage = page + 1;
    setLoading(true);

    try {
      const data = await performanceService.getPerformances({
        genre: genreQuery,
        q: searchQuery,
        region: region || undefined,
        sort,
        page: nextPage,
        size: 10,
      });

      const content = Array.isArray(data?.content) ? data.content : [];

      setPerformances((prev) => [...prev, ...content]);
      setPage(nextPage);
      setHasMore(data?.last === false);
    } catch (error) {
      console.error('추가 공연 조회 실패:', error);
    } finally {
      setLoading(false);
    }
  };

  const pageHeading = searchQuery
    ? '공연 검색 결과'
    : genreQuery
      ? `${genreQuery} 공연`
      : '전체 공연';

  return (
    <main className="performance-list-page">
      <header className="performance-list-header">
        <h1 className="page-title">{pageHeading}</h1>

        <p className="search-result-info">
          {searchQuery ? (
            <>
              <strong>"{searchQuery}"</strong> 검색 결과
            </>
          ) : (
            '관심 있는 공연을 찾아보세요.'
          )}
        </p>
      </header>

      <div className="filter-sort-bar">
        <label className="filter-control">
          <span>지역</span>
          <select
            className="region-select"
            value={region}
            onChange={(event) => setRegion(event.target.value)}
            aria-label="지역 선택"
          >
            <option value="">전체 지역</option>
            <option value="서울">서울특별시</option>
            <option value="경기">경기도</option>
            <option value="인천">인천광역시</option>
          </select>
        </label>

        <label className="filter-control">
          <span>정렬</span>
          <select
            className="sort-select"
            value={sort}
            onChange={(event) => setSort(event.target.value)}
            aria-label="정렬 방식 선택"
          >
            <option value="latest">최신 등록순</option>
            <option value="imminent">공연 임박순</option>
            <option value="priceAsc">낮은 가격순</option>
          </select>
        </label>
      </div>

      {loading && performances.length === 0 ? (
        <div className="empty-result" role="status">
          공연 정보를 불러오는 중입니다.
        </div>
      ) : performances.length > 0 ? (
        <div className="poster-grid five-cols">
          {performances.map((item) => (
            <PerformanceCard
              key={item.performanceId}
              id={item.performanceId}
              title={item.prfnm}
              posterUrl={item.poster}
              startDate={item.prfpdfrom}
              endDate={item.prfpdto}
              venueName={item.venue?.fcltynm || '공연장 정보 없음'}
            />
          ))}
        </div>
      ) : (
        <div className="empty-result">
          조건에 맞는 공연이 없습니다.
        </div>
      )}

      {hasMore && performances.length > 0 && (
        <div className="more-button-wrapper">
          <button
            type="button"
            className="btn-more-pill"
            onClick={handleMore}
            disabled={loading}
          >
            {loading ? '불러오는 중...' : '더보기'}
          </button>
        </div>
      )}
    </main>
  );
}
