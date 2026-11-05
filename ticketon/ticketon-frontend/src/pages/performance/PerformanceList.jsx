import React, { useState, useEffect, useRef } from 'react';
import {
  useSearchParams,
  useLocation,
  useNavigationType,
} from 'react-router-dom';
import { performanceService } from '../../services/performanceService';
import PerformanceCard from '../../components/performance/PerformanceCard';
import './Performance.css';

export default function PerformanceList() {
  const [searchParams] = useSearchParams();
  const location = useLocation();
  const navigationType = useNavigationType();

  const genreQuery = searchParams.get('genre') || '';
  const searchQuery = searchParams.get('q') || '';

  // 현재 목록 페이지의 브라우저 방문 기록별 저장 키
  const storageKey = `ticketon:performance-list:${location.key}`;

  // 상세 페이지에서 뒤로 돌아온 경우에만 이전 목록 상태 복원
  const savedState = useRef(null);

  if (savedState.current === null) {
    try {
      const stored = sessionStorage.getItem(storageKey);

      if (navigationType === 'POP' && stored) {
        const parsed = JSON.parse(stored);

        if (
          parsed.genreQuery === genreQuery &&
          parsed.searchQuery === searchQuery
        ) {
          savedState.current = parsed;
        }
      }
    } catch (error) {
      console.error('공연 목록 상태 복원 실패:', error);
    }
  }

  const restoredState = savedState.current;

  const [performances, setPerformances] = useState(
    restoredState?.performances || []
  );
  const [page, setPage] = useState(restoredState?.page || 0);
  const [hasMore, setHasMore] = useState(
    restoredState?.hasMore ?? true
  );
  const [sort, setSort] = useState(
    restoredState?.sort || 'latest'
  );
  const [region, setRegion] = useState(
    restoredState?.region || ''
  );
  const [loading, setLoading] = useState(false);

  const scrollYRef = useRef(restoredState?.scrollY || 0);
  const skipInitialLoad = useRef(!!restoredState);
  const scrollRestored = useRef(false);

  // 이전 목록의 스크롤 위치 복원
  useEffect(() => {
    if (!restoredState || scrollRestored.current) return;

    scrollRestored.current = true;

    requestAnimationFrame(() => {
      window.scrollTo({
        top: scrollYRef.current,
        behavior: 'instant',
      });
    });
  }, [restoredState]);

  // 스크롤 위치 추적 및 목록 상태 저장
  useEffect(() => {
    const saveScrollPosition = () => {
      scrollYRef.current = window.scrollY;
    };

    window.addEventListener('scroll', saveScrollPosition, {
      passive: true,
    });

    return () => {
      window.removeEventListener('scroll', saveScrollPosition);
    };
  }, []);

  // 현재 공연 목록 상태를 sessionStorage에 저장
  useEffect(() => {
    const saveListState = () => {
      try {
        sessionStorage.setItem(
          storageKey,
          JSON.stringify({
            genreQuery,
            searchQuery,
            performances,
            page,
            hasMore,
            sort,
            region,
            scrollY: scrollYRef.current,
          })
        );
      } catch (error) {
        console.error('공연 목록 상태 저장 실패:', error);
      }
    };

    saveListState();

    return () => {
      saveListState();
    };
  }, [
    storageKey,
    genreQuery,
    searchQuery,
    performances,
    page,
    hasMore,
    sort,
    region,
  ]);

  // 공연 목록 조회
  useEffect(() => {
    // 상세 페이지에서 돌아온 경우 기존 목록을 사용
    if (skipInitialLoad.current) {
      skipInitialLoad.current = false;
      return;
    }

    let cancelled = false;

    const loadPerformances = async () => {
      setLoading(true);
      setPerformances([]);
      setPage(0);
      setHasMore(true);
      scrollYRef.current = 0;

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

        const content = Array.isArray(data?.content)
          ? data.content
          : [];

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

  // 더보기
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

      const content = Array.isArray(data?.content)
        ? data.content
        : [];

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