"""Configuration loaded from the environment.

Defaults target the local docker-compose.infra.yml stack so the service runs
out of the box, exactly like the Spring Boot microservices.
"""

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    # ---- HTTP ----
    server_port: int = 8088

    # ---- Database (notification-db) ----
    db_host: str = "localhost"
    db_port: int = 5448
    db_name: str = "notification_db"
    db_user: str = "splitpay"
    db_password: str = "splitpay_dev_password"

    # ---- RabbitMQ ----
    rabbitmq_host: str = "localhost"
    rabbitmq_port: int = 5672
    rabbitmq_user: str = "guest"
    rabbitmq_password: str = "guest"
    exchange: str = "splitpay.events"
    queue: str = "notification.queue"
    dead_letter_exchange: str = "splitpay.events.dlx"

    # ---- Keycloak (JWT validation) ----
    keycloak_issuer_uri: str = "http://localhost:8180/realms/splitpay"

    # ---- account-service (resolve the caller to a SplitPay profile UUID) ----
    account_service_url: str = "http://localhost:8081"

    # ---- Admin broadcast ----
    # Comma-separated SplitPay profile UUIDs that receive an inbox notification
    # whenever a new profile is created. Defaults to the seeded local admin
    # (admin@splitpay.tn); override it from the environment for other realms.
    admin_user_ids: str = "44444444-4444-4444-4444-444444444444"

    # ---- Security mode ----
    # Local dev only: the caller may be identified by the X-Dev-User header
    # instead of a Keycloak JWT (mirrors the Spring "dev" profile). The caller's
    # SplitPay profile UUID is still resolved through account-service.
    dev_profile: bool = True

    # ---- Eureka ----
    eureka_enabled: bool = True
    eureka_server: str = "http://localhost:8761/eureka"
    app_name: str = "NOTIFICATION-SERVICE"
    instance_host: str = "localhost"
    instance_ip: str = "127.0.0.1"

    @property
    def database_url(self) -> str:
        return (
            f"postgresql+psycopg2://{self.db_user}:{self.db_password}"
            f"@{self.db_host}:{self.db_port}/{self.db_name}"
        )

    @property
    def jwks_uri(self) -> str:
        return f"{self.keycloak_issuer_uri}/protocol/openid-connect/certs"

    @property
    def admin_ids(self) -> list[str]:
        """The configured admin profile UUIDs, trimmed and de-duplicated."""
        seen: list[str] = []
        for raw in self.admin_user_ids.split(","):
            candidate = raw.strip()
            if candidate and candidate not in seen:
                seen.append(candidate)
        return seen


settings = Settings()
