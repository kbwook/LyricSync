# Changelog

All notable changes to **LyricSync** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-12

### Added
- **Media3 코어 재생 엔진**: `ExoPlayer` + `MediaLibraryService` 백그라운드 재생, 곡/폴더/앨범/아티스트/사용자 재생목록 브라우저
- **DDMusic 스타일 가사 엔진 & 오디오 태그 직접 임베딩**:
  - 임베디드 태그 → 캐시 → 동명 `.lrc` → LRCLIB 온라인 자동 탐색
  - 다중 가사 버전 선택, 로컬 `.lrc`/`.txt` 임포트, 수동 편집, 싱크 오프셋(`±0.5s`) 조절
  - JAudiotagger 기반 MP3(`USLT`), FLAC/OGG(`LYRICS`), M4A(`©lyr`) 태그 직접 임베딩 (Android 11+ Scoped Storage 대응)
- **스마트 메타데이터 자동 보완**:
  - 파일명·폴더 휴리스틱 추론 + iTunes Search API / MusicBrainz API 검색
  - 고해상도(600×600) 온라인 앨범아트 다운로드 & 태그 직접 임베딩
  - 다중 곡 일괄 태그 보완 및 가사 자동 임베딩
- **jetAudio+ 스타일 전문가급 음장(DSP) & 출력 기기별 프로파일**:
  - 10/20밴드 그래픽 이퀄라이저, X-Bass, X-Wide, Crystalizer, Schroeder Reverb, ReplayGain + 실시간 RMS AGC, 소프트 리미터
  - 스피커 / 유선 헤드폰 / USB 오디오 / 블루투스 기기별 음장 프로파일 자동 전환
  - 일시정지·재개 페이드 인·아웃 및 트랙 크로스페이드(0~8초)
- **플레이어 UX & 확장 생태계**:
  - Palette API 앨범아트 동적 배경, 더블 탭/좌우 스와이프 제스처, 가속도 센서 흔들기(Shake) 곡 넘김, 슬립 타이머, 속도·피치 조절, A-B 구간 반복
  - M3U / M3U8 플레이리스트 가져오기·내보내기
  - 24밴드 PCM FFT 실시간 오디오 시각화 (`RECORD_AUDIO` 권한 불필요)
  - 홈 화면 위젯(`4×1`/`4×2`), Android Auto 브라우즈 트리 및 음성 검색
  - WebDAV(NAS/클라우드) 스트리밍 브라우저 & 내장 Wi-Fi 파일 전송 HTTP 서버
