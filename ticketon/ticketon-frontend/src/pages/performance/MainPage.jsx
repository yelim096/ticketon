import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { performanceService } from '../../services/performanceService';
import PerformanceCard from '../../components/performance/PerformanceCard';
import './Performance.css';

export default function MainPage() {
  const navigate = useNavigate();
  const [selectedGenre, setSelectedGenre] = useState('');
  const [rankings, setRankings] = useState([]);
  const [upcomingList, setUpcomingList] = useState([]);

  const genres = [
    { label: '뮤지컬', value: '뮤지컬' },
    { label: '서양음악(클래식)', value: '서양음악(클래식)' },
    { label: '연극', value: '연극' },
    { label: '무용(서양/한국무용)', value: '무용(서양/한국무용)' },
    { label: '한국음악(국악)', value: '한국음악(국악)' },
    { label: '대중음악', value: '대중음악' },
  ];

  useEffect(() => {
    loadMainData();
  }, [selectedGenre]);

  const loadMainData = async () => {
    try {
      const [rankingData, upcomingData] = await Promise.all([
        performanceService.getRankings(selectedGenre),
        performanceService.getPerformances({ sort: 'latest', size: 6 }),
      ]);
      setRankings(rankingData || []);
      setUpcomingList(upcomingData.content || []);
    } catch (error) {
      console.error('메인 데이터 로딩 실패:', error);
    }
  };

  return (
    <div className="main-page">
      {/* 상단 배너 섹션 */}
      <section className="main-banner-section">
        <div className="main-banner-card">
          <h2>ticketOn 프리미엄 오픈</h2>
          <p>엄선된 감동의 무대를 지금 바로 만나보세요.</p>
        </div>
      </section>

      {/* 장르 아이콘 갤러리 */}
      <section className="genre-icon-section">
        {genres.map((g) => (
          <div
            key={g.value}
            className="genre-icon-item"
            onClick={() => navigate(`/performances?genre=${g.value}`)}
          >
            <div className="icon-circle">{g.label.slice(0, 2)}</div>
            <span>{g.label}</span>
          </div>
        ))}
      </section>

      {/* 최신 오픈 공연 섹션 */}
      <section className="main-section">
        <div className="section-header">
          <h2>신규 오픈 공연</h2>
          <span className="more-link" onClick={() => navigate('/performances')}>
            전체보기 &gt;
          </span>
        </div>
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
              isUpcoming={true}
            />
          ))}

        </div>
      </section>

      {/* 장르별 랭킹 섹션 */}
      <section className="main-section">
        <div className="section-header">
          <h2>장르별 랭킹</h2>
        </div>

        <div className="genre-chips">
          <button
            className={`chip ${selectedGenre === '' ? 'active' : ''}`}
            onClick={() => setSelectedGenre('')}
          >
            전체
          </button>
          {genres.map((g) => (
            <button
              key={g.value}
              className={`chip ${selectedGenre === g.value ? 'active' : ''}`}
              onClick={() => setSelectedGenre(g.value)}
            >
              {g.label}
            </button>
          ))}
        </div>

        <div className="poster-grid five-cols">

          {rankings.map((item, index) => (
            <div key={item.performanceId} className="ranking-card-wrapper">
              <span className={`rank-number ${index < 3 ? 'top-rank' : ''}`}>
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
      </section>
    </div>
  );
}