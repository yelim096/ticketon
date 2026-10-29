
import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { performanceService } from '../../services/performanceService';
import PerformanceCard from '../../components/performance/PerformanceCard';
import './Performance.css';

const GENRES = [
  { label: '뮤지컬', value: '뮤지컬', icon: 'M' },
  { label: '클래식', value: '서양음악(클래식)', icon: 'C' },
  { label: '연극', value: '연극', icon: 'T' },
  { label: '무용', value: '무용(서양/한국무용)', icon: 'D' },
  { label: '국악', value: '한국음악(국악)', icon: 'K' },
  { label: '대중음악', value: '대중음악', icon: 'P' },
];

export default function MainPage() {
  const navigate = useNavigate();

  const [selectedGenre, setSelectedGenre] = useState('');
  const [rankings, setRankings] = useState([]);
  const [upcomingList, setUpcomingList] = useState([]);
  const [loading, setLoading] = useState(true);
  const [bannerIndex, setBannerIndex] = useState(0);

  useEffect(() => {
    let cancelled = false;

    const loadMainData = async () => {
      setLoading(true);

      try {
        const [rankingData, upcomingData] = await Promise.all([
          performanceService.getRankings(selectedGenre),
          performanceService.getPerformances({
            sort: 'latest',
            page: 0,
            size: 6,
          }),
        ]);

        if (cancelled) return;

        setRankings(Array.isArray(rankingData) ? rankingData : []);
        setUpcomingList(
          Array.isArray(upcomingData?.content)
            ? upcomingData.content
            : []
        );
      } catch (error) {
        if (!cancelled) {
          console.error('메인 데이터 로딩 실패:', error);
          setRankings([]);
          setUpcomingList([]);
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    loadMainData();

    return () => {
      cancelled = true;
    };
  }, [selectedGenre]);

  // 실제 포스터가 있는 공연만 배너 후보로 사용
  const banners = upcomingList
    .filter((item) => item.poster && item.prfnm && item.performanceId)
    .slice(0, 6);

  // 배너 후보가 변경되면 유효한 인덱스로 초기화
  useEffect(() => {
    setBannerIndex(0);
  }, [banners.length]);

  // 배너 자동 전환
  useEffect(() => {
    if (banners.length <= 1) return undefined;

    const timerId = window.setInterval(() => {
      setBannerIndex((prev) => (prev + 1) % banners.length);
    }, 5000);

    return () => window.clearInterval(timerId);
  }, [banners.length]);

  const moveBanner = (direction) => {
    if (banners.length <= 1) return;

    setBannerIndex((prev) =>
      (prev + direction + banners.length) % banners.length
    );
  };

  const goToGenre = (genre) => {
    navigate(`/performances?genre=${encodeURIComponent(genre)}`);
  };

  const goToPerformances = () => {
    navigate('/performances');
  };

  const currentBanner = banners[bannerIndex];

  const formatDate = (value) => {
    if (!value) return '일정 미정';

    if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
      return value.replaceAll('-', '.');
    }

    return value;
  };

  return (
    <main className="main-page">
      {/* 실제 공연 포스터 배너 */}
      <section className="main-banner-section" aria-label="추천 공연">
        {currentBanner ? (
          <div className="main-banner-card image-banner">
            <img
              key={currentBanner.performanceId}
              className="main-banner-image"
              src={currentBanner.poster}
              alt=""
              onError={(event) => {
                event.currentTarget.style.visibility = 'hidden';
              }}
            />

            <div className="main-banner-overlay" />

            <div className="main-banner-content">

              <h1>{currentBanner.prfnm}</h1>

              <p className="main-banner-venue">
                {currentBanner.venue?.fcltynm || '공연장 정보 없음'}
              </p>

              <p className="main-banner-period">
                {formatDate(currentBanner.prfpdfrom)}
                {' ~ '}
                {formatDate(currentBanner.prfpdto)}
              </p>

              <button
                type="button"
                className="main-banner-primary"
                onClick={() =>
                  navigate(
                    `/performances/${currentBanner.performanceId}`
                  )
                }
              >
                공연 자세히 보기
              </button>
            </div>

            {banners.length > 1 && (
              <div className="main-banner-controls">
                <button
                  type="button"
                  className="banner-arrow"
                  onClick={() => moveBanner(-1)}
                  aria-label="이전 공연 배너"
                >
                  ‹
                </button>

                <span className="banner-counter" aria-live="polite">
                  {bannerIndex + 1}
                  <span> / {banners.length}</span>
                </span>

                <button
                  type="button"
                  className="banner-arrow"
                  onClick={() => moveBanner(1)}
                  aria-label="다음 공연 배너"
                >
                  ›
                </button>
              </div>
            )}
          </div>
        ) : (
          <div className="main-banner-card banner-fallback">
            <div className="main-banner-content">
              <span className="main-banner-kicker">
                TICKETON PERFORMANCE
              </span>

              <h1>
                일상에 특별함을 더하는
                <br />
                나만의 무대를 만나보세요
              </h1>

              <p>
                다양한 공연을 찾아보고 나에게 맞는 무대를 만나보세요.
              </p>

              <button
                type="button"
                className="main-banner-primary"
                onClick={goToPerformances}
              >
                공연 둘러보기 →
              </button>
            </div>
          </div>
        )}
      </section>

      {/* 장르 해시태그 바로가기 */}
      <nav className="genre-icon-section" aria-label="공연 장르">
        {GENRES.map((genre) => (
          <button
            key={genre.value}
            type="button"
            className="genre-icon-item"
            onClick={() => goToGenre(genre.value)}
            aria-label={`${genre.label} 공연 보기`}
          >
            <span>#{genre.label}</span>
          </button>
        ))}
      </nav>

      {/* 신규 등록 공연 */}
      <section className="main-section">
        <div className="section-header">
          <div className="section-title-group">
            <h2>신규 등록 공연</h2>
            <p className="section-description">
              새롭게 등록된 공연을 확인해 보세요.
            </p>
          </div>

          <button
            type="button"
            className="more-link"
            onClick={goToPerformances}
          >
            전체보기
          </button>
        </div>

        {loading ? (
          <div className="main-section-status" role="status">
            공연 정보를 불러오는 중입니다.
          </div>
        ) : upcomingList.length > 0 ? (
          <div className="poster-grid six-cols">
            {upcomingList.map((item) => (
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
          <div className="main-section-status">
            표시할 공연 정보가 없습니다.
          </div>
        )}
      </section>

      {/* 장르별 랭킹 */}
      <section
        className="main-section"
        id="main-ranking-section"
      >
        <div className="section-header">
          <div className="section-title-group">
            <h2>인기 공연 랭킹</h2>
            <p className="section-description">
              장르별 인기 공연을 확인해 보세요.
            </p>
          </div>

          <button
            type="button"
            className="more-link"
            onClick={goToPerformances}
          >
            공연 더보기
          </button>
        </div>

        <div className="genre-chips" aria-label="랭킹 장르 선택">
          <button
            type="button"
            className={`chip ${selectedGenre === '' ? 'active' : ''}`}
            aria-pressed={selectedGenre === ''}
            onClick={() => setSelectedGenre('')}
          >
            전체
          </button>

          {GENRES.map((genre) => (
            <button
              key={genre.value}
              type="button"
              className={`chip ${selectedGenre === genre.value ? 'active' : ''
                }`}
              aria-pressed={selectedGenre === genre.value}
              onClick={() => setSelectedGenre(genre.value)}
            >
              {genre.label}
            </button>
          ))}
        </div>

        {loading ? (
          <div className="main-section-status" role="status">
            랭킹을 불러오는 중입니다.
          </div>
        ) : rankings.length > 0 ? (
          <div className="poster-grid five-cols ranking-grid">
            {rankings.map((item, index) => (
              <div
                key={item.performanceId}
                className="ranking-card-wrapper"
              >
                <span
                  className={`rank-number ${index < 3 ? 'top-rank' : ''
                    }`}
                  aria-label={`${index + 1}위`}
                >
                  {index + 1}
                </span>

                <PerformanceCard
                  id={item.performanceId}
                  title={item.prfnm}
                  posterUrl={item.poster}
                  startDate={item.prfpdfrom}
                  endDate={item.prfpdto}
                  venueName={item.venue?.fcltynm || '공연장 정보 없음'}
                />
              </div>
            ))}
          </div>
        ) : (
          <div className="main-section-status">
            해당 장르의 랭킹 정보가 없습니다.
          </div>
        )}
      </section>
    </main>
  );
}
