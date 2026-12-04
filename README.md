# cowork

<img width="255" alt="Icon" src="https://github.com/user-attachments/assets/df49f1f2-59da-408f-86e6-63e44616b063" />

광주소프트웨어마이스터고등학교 협업 관리 플랫폼

Windows와 macOS에서는 설치 후 cowork를 열면 운영 서버에 연결됩니다. 배포용 게이트웨이 주소는 GitHub Actions의 `Prod-CD` 환경 시크릿 `COWORK_GATEWAY_ORIGIN`으로 설정합니다. 경로가 없는 HTTPS 주소를 넣으면 설치본이 API에는 `/api`를 붙이고 채팅 소켓에는 같은 호스트를 사용합니다. 주소 변경은 다음 빌드부터 적용됩니다.

로컬 테스트에서 연결 대상을 바꾸려면 실행 전에 `COWORK_API_BASE_URL`과 `COWORK_CHAT_WS_BASE_URL`을 각각 지정할 수 있습니다.

![Language Stats](https://github-repository-language-graph-wi.vercel.app/api?username=team-cowork&repo=cowork-desktop-app-client&theme=white&langs_count=100)

---
[LICENSE](LICENSE) | [CODE_OF_CONDUCT](CODE_OF_CONDUCT.md)
