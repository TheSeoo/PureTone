# PureTone

[English](README.md) · **한국어**

**Vibecoded local music player** for Android — 고음질 로컬 음악 재생과 싱크 가사에 집중한 뮤직 플레이어입니다.

## 주요 기능

- **고해상도 오디오 엔진**
  - Media3 ExoPlayer + FFmpeg 소프트웨어 디코더 (`FLAC`, `ALAC`, `WAV`, `OPUS`, `MP3`, `M4A`) 및 갭리스(Gapless) 재생
  - 장치별 자동 출력 라우팅 (`32-bit Float PCM`, `Android 14+ Bit-Perfect`, `USB DAC 독점 UAC (libusbdac)`, `Direct PCM`, `Offload`)
  - OEM 이퀄라이저 · Spatializer 우회 직결 옵션 및 원탭 무음 드라이버 자동 측정 · 최적화
  - 코덱 · 비트깊이 · 샘플레이트 · 비트레이트 실시간 신호 경로 확인
- **싱크 가사 & 커스터마이징**
  - 파일 임베디드 태그(`FLAC` / `OGG` / `OPUS` / `MP3` / `M4A`), 로컬 `.lrc`, LRCLIB, 선택적 실험 기능인 YouTube 자막 검색 지원 및 FLAC 직접 임베딩
  - 단어별 하이라이트, 듀엣(`v2:`) 우측 정렬, 번역 가사 병합, 간주 카운트다운, SuperLyric 상태바 가사 연동
  - 안드로이드 애니메이션 배율에 영향받지 않는 스프링 스크롤, 수동 탐색 시 블러 자동 해제(3초 후 복귀), 가사 상단 풀다운 최소화
- **라이브러리 & UI**
  - 곡 · 앨범 · 아티스트 · 플레이리스트 관리, Room 목록 캐싱 + 당겨서 새로고침, 제외 폴더 및 최소 길이 필터
  - 앨범아트 기반 유동 배경(AGSL), Material 3 Expressive 물결 시크바 & 곡 파트 표시, 16:9 원본 비율 커버 지원
  - 재생 화면 하단 버튼 구성 · 정렬 커스터마이징(최대 6개), 전 화면 햅틱 피드백, 휴대폰 · 태블릿(2-Pane) 반응형 레이아웃, 한국어 · 영어 시스템 언어 자동 전환, 내장 [Gyeol Flex](https://github.com/TheSeoo/gyeol-flex) 가변 폰트 (SIL OFL 1.1)

## 스크린샷

> 아래 `docs/screenshots/` 폴더에 동일한 파일명으로 이미지를 넣으면 바로 표시됩니다.

| 라이브러리 | 재생 화면 | 전체 가사 | 설정 |
| :---: | :---: | :---: | :---: |
| ![Library](docs/screenshots/library.png) | ![Now Playing](docs/screenshots/now_playing.png) | ![Lyrics](docs/screenshots/lyrics.png) | ![Settings](docs/screenshots/settings.png) |

<!-- 태블릿 스크린샷을 추가하려면 아래 주석을 해제하고 docs/screenshots/tablet.png 를 넣어주세요.
### 태블릿 레이아웃
![Tablet](docs/screenshots/tablet.png)
-->

## 빌드 방법

- **요구 환경**: JDK 21, Android SDK (`compileSdk 37.2`, `minSdk 28`, `targetSdk 36`)

```bash
./gradlew testDebugUnitTest assembleRelease
```

빌드된 APK는 `app/build/outputs/apk/release/app-release.apk`에 생성됩니다.

> **참고:** YouTube 타임드 자막 검색은 웹 페이지 파싱 기반의 선택적·실험적 기능으로, 외부 페이지 구조 변경 시 동작하지 않을 수 있습니다.

## 라이선스 및 오픈소스 고지

PureTone은 **GNU General Public License v3.0 (GPL-3.0)** 라이선스로 배포됩니다. 전문은 [LICENSE](LICENSE)를 참고하세요.

이 프로젝트는 아래 오픈소스 라이브러리, 서비스 및 폰트를 사용합니다.

- **[nextlib (`nextlib-media3ext`)](https://github.com/anilbeesetti/nextlib)** — GPL-3.0 (FFmpeg Media3 디코더 확장)
- **[libusbdac](https://github.com/ostrichbat2k/libusbdac)** — GPL-3.0 (네이티브 USB Audio Class DAC 드라이버)
- **[SuperLyricApi](https://github.com/HChenX/SuperLyricApi)** — LGPL-2.1 (상태바 가사 연동 API)
- **[Gyeol Flex](https://github.com/TheSeoo/gyeol-flex)** — SIL Open Font License 1.1 ([LICENSES/OFL-1.1.txt](LICENSES/OFL-1.1.txt) 참고, Google Sans Flex & Pretendard GOV 기반 파생 폰트)
- **AndroidX, Jetpack Compose, Media3, Coil, OkHttp, Kotlin Coroutines & Serialization** — Apache-2.0
- **[LRCLIB](https://lrclib.net/)** — 공개 가사 데이터베이스 API (선택적 폴백)
