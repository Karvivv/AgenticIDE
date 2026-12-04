# Local commands. Toolchain paths are set here so nothing depends on shell-profile changes.
SHELL := /bin/bash
JAVA_HOME ?= $(shell /usr/libexec/java_home -v 21+ 2>/dev/null || echo /opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home)
export JAVA_HOME
BAZEL := bazel
DIR ?= $(CURDIR)
APP := //src/main/java:agenticide

.PHONY: help build run test traceability dist test-install bench clean

help:          ## List commands
	@grep -hE '^[a-z-]+:.*##' Makefile | sed 's/:.*##/\t/'

build:         ## Build the app
	$(BAZEL) build $(APP) $(APP)_deploy.jar

run:           ## Open the IDE on DIR (default: this repo)
	$(BAZEL) run $(APP) -- "$(abspath $(DIR))"

test:          ## All tests + scenario traceability (PLT-1)
	$(BAZEL) test //...
	scripts/check-traceability.sh

traceability:  ## Only the scenario traceability check
	scripts/check-traceability.sh

dist:          ## dist/AgenticIDE.jar, dist/install.sh and dist/AgenticIDE.zip and dist/agenticide-install.txt (from source) for other Mac users (PLT-2, D6)
	$(BAZEL) build $(APP)_deploy.jar
	mkdir -p dist
	cp -f bazel-bin/src/main/java/agenticide_deploy.jar dist/AgenticIDE.jar
	cp -f packaging/install.sh dist/install.sh
	chmod 644 dist/AgenticIDE.jar && chmod 755 dist/install.sh
	rm -rf dist/zip && mkdir -p dist/zip/AgenticIDE
	cp dist/AgenticIDE.jar dist/install.sh packaging/INSTALL.txt dist/zip/AgenticIDE/
	cd dist/zip && rm -f ../AgenticIDE.zip && zip -qrX ../AgenticIDE.zip AgenticIDE
	rm -rf dist/zip
	scripts/source-installer.sh
	@ls -lh dist

test-install: dist ## Install into a temporary HOME and check the bundle (PLT-2.1)
	scripts/test-install.sh

bench: dist    ## Launch time and memory against the PRF-1 budget
	scripts/bench.sh

clean:         ## Remove build outputs
	$(BAZEL) clean
	rm -f dist/AgenticIDE.jar dist/install.sh dist/AgenticIDE.zip dist/agenticide-install.txt
