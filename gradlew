#!/bin/sh
# Minimal wrapper bootstrap. GitHub Actions uses Gradle installed by wrapper below.
exec gradle "$@"
