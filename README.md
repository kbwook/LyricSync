# LyricSync

고기능 오디오 재생·음장(DSP)·브라우저 기능과 실시간 싱크 가사 자동 탐색·오디오 파일 태그 직접 임베딩·스마트 메타데이터 자동 보완 기능을 통합한 Android 음악 플레이어입니다.

## 주요 기능

- **오디오 재생 & 브라우저 (Media3)**
  - 곡 / 폴더 / 앨범 / 아티스트 / 사용자 재생목록 탐색 및 M3U·M3U8 가져오기/내보내기
  - 재생 속도·피치 조절, A-B 구간 반복, 긴 트랙 이어듣기, 슬립 타이머, 더블 탭/좌우 스와이프 제스처, 흔들기(Shake) 곡 넘김
- **실시간 싱크 가사 & 오디오 태그 직접 임베딩**
  - 임베디드 태그 → 캐시 → 동명 `.lrc` → **LRCLIB 온라인 자동 탐색**
  - 다중 가사 버전 선택, 로컬 `.lrc`/`.txt` 임포트, 수동 편집, 싱크 오프셋(`±0.5s`) 조절
  - JAudiotagger 기반 오디오 파일 태그(`USLT`/`LYRICS`/`©lyr`) 직접 임베딩 (Android 11+ Scoped Storage 대응)
- **누락 메타데이터 스마트 자동 보완**
  - 파일명·폴더 휴리스틱 추론 + **iTunes Search API / MusicBrainz API** 검색으로 제목·가수/그룹·앨범·고해상도 앨범아트 태그 자동 기록 및 가사 탐색 연계
  - 다중 곡 일괄 태그·가사 자동 임베딩 지원
- **전문가급 음장(DSP) & 출력 기기별 프로파일**
  - 10/20밴드 그래픽 EQ, X-Bass, X-Wide, Crystalizer, Schroeder Reverb, ReplayGain + 실시간 RMS AGC, 소프트 리미터
  - 스피커 / 유선 헤드폰 / USB 오디오 / 블루투스 기기별 음장 프로파일 자동 전환
  - 일시정지·재개 페이드 인·아웃 및 트랙 크로스페이드(0~8초)
- **확장 생태계**
  - 24밴드 PCM FFT 실시간 오디오 시각화 (`RECORD_AUDIO` 권한 불필요)
  - 홈 화면 위젯 (`4×1`/`4×2`), Android Auto 브라우즈 트리 및 음성 검색
  - WebDAV(NAS/클라우드) 스트리밍 브라우저 & 내장 Wi-Fi 파일 전송 HTTP 서버

## 빌드 방법

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

## 버전 관리 및 릴리즈 배포 (Semantic Versioning)

1. `version.properties`에서 `VERSION_MAJOR`, `VERSION_MINOR`, `VERSION_PATCH`, `VERSION_CODE`를 업데이트합니다.
2. `CHANGELOG.md`에 변경 이력을 기록합니다.
3. 커밋 후 버전 태그(`v*.*.*`)를 푸시하면 GitHub Actions(`.github/workflows/release.yml`)가 단위 테스트와 R8 릴리즈 APK 빌드를 실행해 **GitHub Releases**에 자동으로 업로드합니다.

```bash
git add version.properties CHANGELOG.md
git commit -m "chore(release): bump version to v1.0.1"
git tag -a v1.0.1 -m "Release v1.0.1"
git push origin main --tags
```

