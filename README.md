# Library Management System — Microservices & DevOps

Hệ thống quản lý thư viện theo kiến trúc **Microservices** (Java 21, Spring Boot 3.4, Gradle, PostgreSQL, RabbitMQ, Nginx) tích hợp đầy đủ quy trình **DevOps** (Docker, Docker Compose, GitHub Actions CI/CD, GHCR, Trivy, Prometheus, Grafana, Fluent Bit + Elasticsearch + Kibana).

## 1. Kiến trúc hệ thống

```mermaid
flowchart LR
    Client["Client / Postman / Web"] --> GW["Nginx API Gateway (:8080)\n+ X-Correlation-ID"]
    GW --> Catalog["catalog-service (:8081)"]
    GW --> Member["member-service (:8082)"]
    GW --> Inventory["inventory-service (:8083)"]
    GW --> Circulation["circulation-service (:8084)"]
    GW --> Fine["fine-service (:8085)"]
    GW --> Notification["notification-service (:8086)"]

    Circulation -->|REST + timeout/retry| Member
    Circulation -->|REST atomic checkout/release| Inventory
    Circulation -->|Domain events| RMQ["RabbitMQ\n(library.events + DLQ)"]
    RMQ --> Fine
    RMQ --> Notification
    Fine -->|fine.created| RMQ

    Catalog --> PG[("PostgreSQL 16\n6 DB & 6 user riêng")]
    Member --> PG
    Inventory --> PG
    Circulation --> PG
    Fine --> PG
    Notification --> PG

    Catalog & Member & Inventory & Circulation & Fine & Notification -->|/actuator/prometheus| Prom["Prometheus"]
    Prom --> Graf["Grafana"]
    Catalog & Member & Inventory & Circulation & Fine & Notification -->|JSON stdout logs| FB["Fluent Bit"]
    FB --> ES["Elasticsearch"]
    ES --> Kib["Kibana"]
```

### Vì sao chọn **Monorepo**?
- 6 microservices dùng chung cấu hình Java 21, Spring Boot, Checkstyle, JaCoCo, `common-lib` (Correlation ID, JSON logging, Event contracts, Exception handler), giúp tránh trùng lặp và lệch phiên bản.
- Một `Dockerfile` multi-stage dùng tham số `SERVICE_NAME` + GitHub Actions matrix build giúp CI/CD vẫn build/quét/push **từng image độc lập** lên GHCR.

## 2. Phân rã 6 Microservices

| Service | Port | Database (user riêng) | Trách nhiệm chính |
|---|---:|---|---|
| `catalog-service` | `8081` | `catalog_db` (`catalog_user`) | Quản lý đầu sách, tác giả, thể loại và tìm kiếm |
| `member-service` | `8082` | `member_db` (`member_user`) | Quản lý độc giả, thẻ thư viện, trạng thái & hạn thẻ |
| `inventory-service` | `8083` | `inventory_db` (`inventory_user`) | Quản lý bản sao, kiểm tra khả dụng, giữ/trả nguyên tử (chống mượn trùng) |
| `circulation-service` | `8084` | `circulation_db` (`circulation_user`) | Mượn, trả, gia hạn, hạn trả, idempotency, quét sắp đến hạn/quá hạn |
| `fine-service` | `8085` | `fine_db` (`fine_user`) | Tính phí phạt mô phỏng khi quá hạn/trả muộn (idempotent theo event & loan) |
| `notification-service` | `8086` | `notification_db` (`notification_user`) | Lưu thông báo mượn/gia hạn/trả, sắp đến hạn, quá hạn và phát sinh phạt |

> **Cô lập dữ liệu:** PostgreSQL dùng 1 container để tối ưu RAM trên VPS, nhưng script `infra/postgres/init-databases.sh` tạo **6 database và 6 user tách biệt**, thu hồi quyền `PUBLIC` để mỗi service không thể truy cập chéo DB của service khác.

## 3. Luồng nghiệp vụ chính & xử lý rủi ro

1. Độc giả tìm sách (`GET /api/v1/books?keyword=...`) và kiểm tra số bản sao khả dụng (`GET /api/v1/inventory/books/{bookId}/availability`).
2. `circulation-service` tạo phiếu mượn (`POST /api/v1/circulation/loans` hỗ trợ header `Idempotency-Key`):
   - Kiểm tra thẻ còn hiệu lực qua `member-service`.
   - Gọi `inventory-service` thực hiện **atomic conditional UPDATE** (`WHERE status = 'AVAILABLE'`) → **ngăn mượn vượt số lượng & ngăn 1 bản sao cấp cho 2 độc giả**.
   - Nếu lưu phiếu mượn thất bại → tự động **compensate release** bản sao.
   - Phát sự kiện `circulation.borrowed` qua RabbitMQ.
3. Gia hạn (`POST /api/v1/circulation/loans/{id}/renew`): kiểm tra trạng thái, chưa quá hạn và không vượt `maxRenewals`.
4. Trả sách (`POST /api/v1/circulation/loans/{id}/return`): idempotent, tính `overdueDays` ở server (không tin phí phạt từ client), trả bản sao về `AVAILABLE`, phát `circulation.returned`.
5. `fine-service` tính phí phạt (`overdueDays * dailyRate`, có trần `maxCap`) và phát `fine.created`; `notification-service` lưu thông báo tương ứng.
6. Quét hạn trả (`POST /api/v1/circulation/loans/scan-due` hoặc cron job) phát `circulation.due_soon` / `circulation.overdue`.

## 4. API chính (qua Gateway `http://localhost:8080`)

| Nhóm | Method & Path | Mô tả |
|---|---|---|
| Health | `GET /health` | Kiểm tra Nginx Gateway |
| Catalog | `POST /api/v1/books`, `GET /api/v1/books?keyword=&author=&category=`, `GET/PUT/DELETE /api/v1/books/{id}` | Đầu sách & tìm kiếm |
| Member | `POST /api/v1/members`, `GET /api/v1/members/{id}`, `PUT /api/v1/members/{id}/card-status` | Độc giả & thẻ |
| Inventory | `POST /api/v1/inventory/copies`, `GET /api/v1/inventory/books/{bookId}/availability`, `PUT /api/v1/inventory/copies/{copyCode}/status` | Bản sao & khả dụng |
| Circulation | `POST /api/v1/circulation/loans`, `POST /api/v1/circulation/loans/{id}/renew`, `POST /api/v1/circulation/loans/{id}/return`, `POST /api/v1/circulation/loans/scan-due` | Mượn/gia hạn/trả/quét hạn |
| Fine | `GET /api/v1/fines/loans/{loanId}`, `GET /api/v1/fines/members/{memberId}`, `POST /api/v1/fines/{id}/pay`, `POST /api/v1/fines/{id}/waive` | Phí phạt mô phỏng |
| Notification | `GET /api/v1/notifications/members/{memberId}`, `POST /api/v1/notifications/{id}/read` | Thông báo |

Xem bộ request mẫu đầy đủ tại [Library-Management.postman_collection.json](postman/Library-Management.postman_collection.json).

## 5. Build, kiểm thử & chạy local

### Yêu cầu
- JDK 21 (khuyến nghị)
- Docker & Docker Compose v2

### Kiểm tra code & test (Gradle)
```bash
./gradlew check bootJar
```
Bao gồm: compile Java 21, **Checkstyle** (chặn lỗi style), **JUnit 5 + Mockito + Integration Test (H2 PostgreSQL mode)**, và báo cáo coverage **JaCoCo**.

### Chạy toàn bộ hệ thống bằng Docker Compose (build local)
```bash
cp .env.example .env
# Sửa toàn bộ mật khẩu placeholder trong .env
docker compose -f docker-compose.yml -f docker-compose.build.yml up -d --build
./scripts/smoke-test.sh http://localhost:8080
```

Các cổng truy cập (mặc định bind nội bộ `127.0.0.1` cho công cụ quản trị):
- API Gateway: `http://localhost:8080`
- Prometheus: `http://127.0.0.1:9090` (alerts: `ServiceDown`, `HighHttpErrorRate`)
- Grafana: `http://127.0.0.1:3000` (đăng nhập bằng `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD`)
- Elasticsearch: `http://127.0.0.1:9200`
- Kibana: `http://127.0.0.1:5601` (tạo Data View với index pattern `library-logs-*`, time field `timestamp`)

## 6. Triển khai CI/CD & VPS

### GitHub Secrets cần cấu hình
- `VPS_HOST`, `VPS_USER`, `VPS_PORT` (mặc định `22`), `VPS_SSH_KEY`, `VPS_APP_DIR` (mặc định `/opt/library-management`)
- `GITHUB_TOKEN` (tự động cấp sẵn cho `packages: write` để push/pull GHCR)

### Quy trình chuẩn bị trên Linux VPS (khuyến nghị ≥ 4 vCPU / 8 GB RAM / 50 GB SSD)
```bash
sudo sysctl -w vm.max_map_count=262144
echo "vm.max_map_count=262144" | sudo tee -a /etc/sysctl.conf
# Bắt buộc tạo Swap 2-4GB nếu RAM 6-8GB
sudo mkdir -p /opt/library-management
# Tạo file /opt/library-management/.env từ .env.example (không commit lên Git)
```

### Deploy & Rollback thủ công
```bash
./scripts/deploy.sh ghcr.io/<owner>/library-management sha-<commit>
./scripts/rollback.sh ghcr.io/<owner>/library-management sha-<previous_good_commit>
```

## 7. Quy tắc nhánh & commit
- Nhánh chính: `main` / `master` (bật branch protection yêu cầu CI pass & PR review).
- Nhánh tính năng: `feat/<mo-ta>`, `fix/<mo-ta>`, `devops/<mo-ta>`, `refactor/<mo-ta>`.
- Commit message theo Conventional Commits: `feat:`, `fix:`, `test:`, `chore:`, `ci:`, `docs:`, `refactor:`.

## 8. Kịch bản demo bắt buộc (checklist)
1. Tạo PR thay đổi code → CI chạy build/test/Trivy; cố ý làm fail 1 test để xác nhận pipeline chặn merge.
2. Merge PR → CD gắn tag `sha-<commit>`, push GHCR, deploy lên VPS và chạy smoke test.
3. Import Postman collection, gửi request nghiệp vụ → quan sát dashboard thật trên Grafana.
4. Truy vấn Kibana theo `correlationId: "demo-corr-001"` để xem log xuyên suốt Gateway → Services → RabbitMQ consumer.
5. `docker stop inventory-service` → quan sát cảnh báo `ServiceDown` trên Prometheus/Grafana → kiểm tra log lỗi trên Kibana → `docker start inventory-service` để khôi phục.
6. Deploy tag lỗi kiểm soát → `scripts/deploy.sh` fail smoke test và tự rollback về `.last_good_tag` (hoặc gọi `scripts/rollback.sh`).
