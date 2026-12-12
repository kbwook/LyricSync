# Changelog

All notable changes to **LyricSync** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.1.0] - 2026-12-12

### Fixed
- **뒤로가기 시 원래 탭·폴더/앨범/아티스트/재생목록 상태 유지**: 플레이어 화면에서 뒤로가기 시 곡 탭으로 초기화되지 않고 재생을 시작한 원래 탭과 하위 폴더 위치로 정확히 복귀하도록 개선
- **미니 플레이어 하단 내비게이션 바 겹침 수정**: `navigationBarsPadding()` 적용으로 재생/일시정지·다음 곡 버튼이 시스템 내비게이션 바 위로 안전하게 표시되도록 수정
- **동일 곡 재선택 시 처음부터 재생되는 문제 수정**: 현재 재생 중인 곡을 다시 탭하면 처음부터 재시작하지 않고 현재 재생 상태를 그대로 유지하며 플레이어 화면으로 진입

### Added
- **음성녹음 폴더 자동 제외 & 폴더 숨기기/복원 관리**: `Recordings`/`Call`/`음성녹음` 등 비음원 폴더 및 벨소리/알람을 기본 제외하고, 폴더 탭에서 원하지 않는 폴더를 즉시 숨기거나 설정에서 복원 가능
- **재생목록 편집 & 다중 선택으로 재생목록 생성/추가**:
  - 재생목록을 탭하면 상세/편집 화면으로 진입해 검색형 멀티 선택으로 바로 음원 추가/제거/재생 가능
  - 곡/폴더/앨범/아티스트 리스트에서 길게 누르기 또는 다중 선택 모드로 여러 곡(또는 폴더 전체)을 선택해 새 재생목록 생성 및 기존 재생목록에 일괄 추가 지원

### Changed
- **음악 재생 중심 UI/UX 개편**: 메인 리스트에서 태그 누락 배너·개별 태그 보완 버튼을 제거해 깔끔한 재생 UI로 정리하고, 스마트 태그 관리·일괄 보완·폴더 제외 관리·네트워크/Wi-Fi 전송을 상단 더보기(`⋮`) 도구 메뉴로 분리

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
