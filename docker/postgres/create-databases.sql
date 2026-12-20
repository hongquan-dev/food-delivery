-- Databases of the services, run by the db-init container on every docker compose up: each one is created only if it
-- is missing, so the script is safe to run again and also fills in a database added after the volume was created.
-- Tables come from Flyway when each service starts. A new service with a database adds one line here
SELECT 'CREATE DATABASE "FD_auth_db"' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'FD_auth_db')\gexec
SELECT 'CREATE DATABASE "FD_order_db"' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'FD_order_db')\gexec
SELECT 'CREATE DATABASE "FD_restaurant_db"' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'FD_restaurant_db')\gexec
SELECT 'CREATE DATABASE "FD_notification_db"' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'FD_notification_db')\gexec
