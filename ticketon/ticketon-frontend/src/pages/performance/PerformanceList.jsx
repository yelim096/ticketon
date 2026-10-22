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

  const genreQuery = searchParams.get('genre') || '';
  const searchQuery = searchParams.get('q') || '';

  useEffect(() => {
    setPerformances([]);
    setPage(0);
    setHasMore(true);
    loadPerformances(0, true);
  }, [genreQuery, searchQuery, sort, region]);

  const loadPerformances = async (pageNum, isReset = false) => {
    try {
      const data = await performanceService.getPerformances({
        genre: genreQuery,
        q: searchQuery,
        region: region || undefined,
        sort: sort,
        page: pageNum,
        size: 10,
      });

      const newContent = data.content || [];

      setPerformances((prev) =>
        isReset ? newContent : [...prev, ...newContent]
      );

      setHasMore(!data.last);
    } catch (error) {
      console.error('공연 목록 조회 실패:', error);
    }
  };

  const handleRegionChange = (e) => {
    setRegion(e.target.value);
    setPage(0);
    setPerformances([]);
    setHasMore(true);
  };

  const handleMore = () => {
    const nextPage = page + 1;
    setPage(nextPage);
    loadPerformances(nextPage, false);
  };

  return (
    <div className="performance-list-page">
      <h1 className="page-title">
        {genreQuery ? `${genreQuery} 공연` : '전체 공연'}
      </h1>

      {searchQuery && (
        <p className="search-result-info">
          "<strong>{searchQuery}</strong>" 검색 결과입니다.
        </p>
      )}

      <div className="filter-sort-bar">
        <select
          className="region-select"
          value={region}
          onChange={handleRegionChange}
          aria-label="지역 선택"
        >
          <option value="">전체 지역</option>
          <option value="서울특별시">서울특별시</option>
          <option value="경기도">경기도</option>
          <option value="인천광역시">인천광역시</option>
        </select>

        <select
          className="sort-select"
          value={sort}
          onChange={(e) => setSort(e.target.value)}
          aria-label="정렬 방식 선택"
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
            title={item.prfnm}
            posterUrl={item.poster}
            startDate={item.prfpdfrom}
            endDate={item.prfpdto}
            venueName={item.venue?.fcltynm || '공연장 정보 없음'}
          />
        ))}
      </div>

      {performances.length === 0 && (
        <p className="empty-result">
          조건에 맞는 공연이 없습니다.
        </p>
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