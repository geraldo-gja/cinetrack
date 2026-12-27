FROM postgres:19.0-alpine3.25@sha256:6b82e2d3451fb17269ec8993e3aaad8e02f8d729c8c207a0a3cb83a3e938b6b8
RUN mkdir /run/cinetrack && chown postgres:postgres /run/cinetrack
COPY init.sql /docker-entrypoint-initdb.d/01-app-role.sql
