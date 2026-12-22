// ==============================================================================
// VOLTIK · Modular Monorepo CI/CD Pipeline (Jenkinsfile)
// Architecture: Config-Driven (deploy_config.json) + Path-Based Change Detection
// ==============================================================================

def currentStage = 'Initialization'
def config = [:]
def targetEnv = 'staging'

// Service execution flags dynamically resolved via git change detection
def changedApi = false
def changedDb = false
def changedWeb = false
def changedML = false
def changedAndroid = false
def changedIOS = false
def isFullBuild = false

// Splits `git diff --name-only` output into paths.
@NonCPS
def changedPaths(String out) {
    return out.readLines().collect { it.trim() }.findAll { it }
}

// True when a path starts with one of the prefixes. A prefix match, so
// 'api/' is the top-level contract folder and never apps/web/src/api/.
@NonCPS
def touches(List paths, List prefixes) {
    return paths.any { p -> prefixes.any { prefix -> p.startsWith(prefix) } }
}

pipeline {
    agent any

    options {
        disableConcurrentBuilds()
        timeout(time: 30, unit: 'MINUTES')
    }

    environment {
        BRANCH_NAME = "${env.BRANCH_NAME}"
        INFRA_DIR = "voltik-infra"
    }

    stages {
        // ----------------------------------------------------------------------
        // STAGE 1: PREPARATION & CHANGE DETECTION
        // ----------------------------------------------------------------------
        stage('Stage 1: Preparation & Change Detection') {
            steps {
                script {
                    currentStage = env.STAGE_NAME
                    echo "🔍 Inspecting target branch and git change set..."

                    if (env.BRANCH_NAME == 'main') {
                        targetEnv = 'production'
                    } else {
                        targetEnv = 'staging'
                    }
                    echo "🎯 Target Environment: ${targetEnv.toUpperCase()}"

                    dir(env.INFRA_DIR) {
                        git branch: 'main', credentialsId: 'github-credentials', url: 'https://github.com/Voltik-Health/voltik-infra.git'
                    }

                    config = readJSON file: "${env.INFRA_DIR}/Jenkins/deploy_config.json"
                    echo "📋 Configuration loaded: Project ${config.project} v${config.version}"

                    def commitMsg = sh(script: 'git log -1 --pretty=%B', returnStdout: true).trim()
                    if (commitMsg.contains('[FULL_BUILD]') || env.BRANCH_NAME == 'main') {
                        isFullBuild = true
                        echo "🚀 FULL BUILD ENABLED: All modules will be validated."
                    }

                    // What changed, against the right base. Not HEAD~1: when a PR is
                    // up to date with its target, Jenkins' merge is a fast-forward and
                    // HEAD~1 is just the PR's previous commit; a "rebase and merge" of
                    // several commits into a branch hides all but the last one too.
                    //   - a PR: everything since it left its target branch;
                    //   - a branch: everything since its last successful build.
                    // If the base can't be found, every module is checked.
                    def paths = []
                    if (!isFullBuild) {
                        def base = null
                        if (env.CHANGE_ID) {
                            def haveTarget = sh(script: 'git rev-parse --verify --quiet "refs/remotes/origin/$CHANGE_TARGET" >/dev/null', returnStatus: true) == 0
                            if (!haveTarget) {
                                try {
                                    withCredentials([gitUsernamePassword(credentialsId: 'github-credentials', gitToolName: 'Default')]) {
                                        sh 'git fetch --no-tags --quiet origin "+refs/heads/$CHANGE_TARGET:refs/remotes/origin/$CHANGE_TARGET"'
                                    }
                                    haveTarget = true
                                } catch (Throwable e) {
                                    // Also an unknown step (an old Git plugin): fall back to a full build.
                                    echo "⚠️ Could not fetch the target branch ${env.CHANGE_TARGET}: ${e.message}"
                                }
                            }
                            if (haveTarget) {
                                base = "origin/${env.CHANGE_TARGET}..."
                            }
                        } else if (env.GIT_PREVIOUS_SUCCESSFUL_COMMIT &&
                                   sh(script: 'git cat-file -e "$GIT_PREVIOUS_SUCCESSFUL_COMMIT^{commit}" 2>/dev/null', returnStatus: true) == 0) {
                            base = "${env.GIT_PREVIOUS_SUCCESSFUL_COMMIT}.."
                        }

                        if (base == null) {
                            isFullBuild = true
                            echo "🚀 No base to compare with (first build, or the target branch is missing): all modules will be validated."
                        } else {
                            withEnv(["DIFF_RANGE=${base}HEAD"]) {
                                paths = changedPaths(sh(script: 'git diff --name-only "$DIFF_RANGE"', returnStdout: true))
                            }
                            echo "📝 Changed since ${base}HEAD (${paths.size()} files):\n${paths.join('\n')}"
                        }
                    }

                    if (isFullBuild || touches(paths, ['backend/', 'api/'])) {
                        changedApi = true
                        echo "  ✔ Module API (Go): ACTIVATED"
                    }
                    if (isFullBuild || touches(paths, ['database/'])) {
                        changedDb = true
                        echo "  ✔ Module Database: ACTIVATED"
                    }
                    if (isFullBuild || touches(paths, ['apps/web/', 'docs/design/tokens.json'])) {
                        changedWeb = true
                        echo "  ✔ Module Web (React): ACTIVATED"
                    }
                    if (isFullBuild || touches(paths, ['ml/'])) {
                        changedML = true
                        echo "  ✔ Module ML (FastAPI / Iris): ACTIVATED"
                    }
                    if (isFullBuild || touches(paths, ['apps/android/'])) {
                        changedAndroid = true
                        echo "  ✔ Module Android: ACTIVATED"
                    }
                    if (isFullBuild || touches(paths, ['apps/ios/'])) {
                        changedIOS = true
                        echo "  ✔ Module iOS: ACTIVATED"
                    }
                }
            }
        }

        // ----------------------------------------------------------------------
        // STAGE 2: TESTS & QUALITY GATES (Parallel execution for changed modules)
        // ----------------------------------------------------------------------
        stage('Stage 2: Tests & Quality Gates') {
            // The stages run in parallel: each one names itself in currentStage only when it
            // fails, so the Slack card shows the stage that broke, not the last one to start.
            parallel {
                stage('Test: Database') {
                    when { expression { return changedDb && config.modules.database.enabled } }
                    steps {
                        script {
                            try {
                                echo "🔍 Validating SQL schema migrations..."
                                sh config.modules.database.validate_cmd
                            } catch (e) {
                                currentStage = 'Test: Database'
                                throw e
                            }
                        }
                    }
                }

                stage('Test: Backend Go API') {
                    // Also for a change in database/ alone: these tests apply the migrations.
                    when { expression { return (changedApi || changedDb) && config.modules.backend_api.enabled } }
                    steps {
                        script {
                            try {
                                echo "🧪 Contract lint, Go vet and tests, with a throwaway PostgreSQL for the integration tests..."
                                sh 'REDOCLY_TELEMETRY=off npx --yes @redocly/cli@2 lint api/openapi.yaml --config redocly.yaml'
                                // On voltik-net, like the Jenkins container, under a name only this build uses.
                                // A hash, not BUILD_TAG itself: branch names make host names over 63 characters.
                                def pg = 'voltik-ci-pg-' + sh(returnStdout: true, script: 'printf %s "$BUILD_TAG" | sha1sum | cut -c1-12').trim()
                                try {
                                    withEnv(["CI_PG=${pg}"]) {
                                        sh '''
                                            docker run -d --rm --name "$CI_PG" --network voltik-net --memory 512m \
                                              -e POSTGRES_PASSWORD=ci postgres:17-alpine >/dev/null
                                            for i in $(seq 1 60); do
                                              docker exec "$CI_PG" pg_isready -h 127.0.0.1 -U postgres -q && break
                                              sleep 1
                                            done
                                            docker exec -i -e POSTGRES_USER=postgres -e VOLTIK_MIGRATIONS_PASSWORD=ci \
                                              -e VOLTIK_API_PASSWORD=ci -e VOLTIK_READONLY_PASSWORD=ci "$CI_PG" bash < database/init/01-roles.sh
                                            docker exec -i -e POSTGRES_USER=postgres "$CI_PG" bash < database/local/02-test-database.sh
                                        '''
                                    }
                                    dir(config.modules.backend_api.dir) {
                                        withEnv([
                                            "VOLTIK_TEST_DATABASE_URL=postgres://voltik_migrations:ci@${pg}:5432/voltik_test?sslmode=disable",
                                            "VOLTIK_TEST_API_DATABASE_URL=postgres://voltik_api:ci@${pg}:5432/voltik_test?sslmode=disable",
                                        ]) {
                                            sh "go vet ./..."
                                            sh config.modules.backend_api.test_cmd
                                        }
                                    }
                                } finally {
                                    sh "docker rm -f ${pg} >/dev/null 2>&1 || true"
                                }
                            } catch (e) {
                                currentStage = 'Test: Backend Go API'
                                throw e
                            }
                        }
                    }
                }

                stage('Test: Web Portal') {
                    when { expression { return changedWeb && config.modules.web.enabled } }
                    steps {
                        script {
                            try {
                                echo "🧪 Running Web portal tests..."
                                dir(config.modules.web.dir) {
                                    sh config.modules.web.install_cmd
                                    sh config.modules.web.typecheck_cmd
                                    sh config.modules.web.lint_cmd
                                    sh config.modules.web.test_cmd
                                }
                            } catch (e) {
                                currentStage = 'Test: Web Portal'
                                throw e
                            }
                        }
                    }
                }

                stage('Test: ML Service') {
                    when { expression { return changedML && config.modules.ml_service.enabled } }
                    steps {
                        script {
                            try {
                                echo "🧪 Running Python ML lint & tests..."
                                dir(config.modules.ml_service.dir) {
                                    sh config.modules.ml_service.install_cmd
                                    sh config.modules.ml_service.lint_cmd
                                    sh config.modules.ml_service.test_cmd
                                }
                            } catch (e) {
                                currentStage = 'Test: ML Service'
                                throw e
                            }
                        }
                    }
                }
            }
        }

        // ----------------------------------------------------------------------
        // STAGE 3: CONTAINER IMAGE BUILD (Docker)
        // ----------------------------------------------------------------------
        stage('Stage 3: Build Container Images') {
            when {
                allOf {
                    expression { return env.CHANGE_ID == null }
                    anyOf {
                        branch 'staging'
                        branch 'main'
                    }
                    expression { return (changedApi || changedWeb || changedML) }
                }
            }
            steps {
                script {
                    currentStage = env.STAGE_NAME
                    def shortSha = sh(script: 'git rev-parse --short=7 HEAD', returnStdout: true).trim()
                    def imageTag = (targetEnv == 'production') ? "prod-${shortSha}" : 'staging'

                    if (changedApi && config.modules.backend_api.enabled) {
                        echo "🐳 Building Backend API image (voltik-api:${imageTag})..."
                        sh "docker build -t voltik-api:${imageTag} -f backend/Dockerfile backend"
                    }
                    if (changedWeb && config.modules.web.enabled) {
                        echo "🐳 Building Web Portal image (voltik-web:${imageTag})..."
                        sh "docker build -t voltik-web:${imageTag} -f apps/web/Dockerfile apps/web"
                    }
                    if (changedML && config.modules.ml_service.enabled) {
                        // prod-<sha> like the API and web, so an older image can be found again
                        echo "🐳 Building ML Service image (voltik-ml:${imageTag})..."
                        sh "docker build -t voltik-ml:${imageTag} -f ml/Dockerfile ml"
                    }
                }
            }
        }

        // ----------------------------------------------------------------------
        // STAGE 4: SERVER DEPLOYMENT & VERIFICATION
        // ----------------------------------------------------------------------
        stage('Stage 4: Server Deployment') {
            when {
                allOf {
                    expression { return env.CHANGE_ID == null }
                    anyOf {
                        branch 'staging'
                        branch 'main'
                    }
                }
            }
            steps {
                script {
                    currentStage = env.STAGE_NAME

                    def shortSha = sh(script: 'git rev-parse --short=7 HEAD', returnStdout: true).trim()
                    def deployTag = (targetEnv == 'production') ? "prod-${shortSha}" : 'staging'

                    if (changedDb && config.modules.database.enabled) {
                        echo "🚀 Applying database migrations (${targetEnv})..."
                        sh "bash ${env.INFRA_DIR}/Jenkins/scripts/deploy.sh ${targetEnv} db"
                    }

                    if (changedApi && config.modules.backend_api.enabled) {
                        echo "🚀 Deploying Backend API service (${targetEnv}, tag ${deployTag})..."
                        sh "bash ${env.INFRA_DIR}/Jenkins/scripts/deploy.sh ${targetEnv} api ${deployTag}"
                    }

                    if (changedWeb && config.modules.web.enabled) {
                        echo "🚀 Deploying Web Portal service (${targetEnv}, tag ${deployTag})..."
                        sh "bash ${env.INFRA_DIR}/Jenkins/scripts/deploy.sh ${targetEnv} web ${deployTag}"
                    }

                    if (changedML && config.modules.ml_service.enabled) {
                        // Record the running image first: rollback.sh goes back to it if the new one fails.
                        echo "📦 Recording the current ML image (${targetEnv})..."
                        sh "bash ${env.INFRA_DIR}/Jenkins/scripts/backup.sh ${targetEnv} ml"
                        echo "🚀 Deploying ML Service (${targetEnv}, tag ${deployTag})..."
                        sh "bash ${env.INFRA_DIR}/Jenkins/scripts/deploy.sh ${targetEnv} ml ${deployTag}"
                    }
                }
            }
        }
    }

    // --------------------------------------------------------------------------
    // POST-BUILD ACTIONS: NOTIFICATIONS & WORKSPACE CLEANUP
    // --------------------------------------------------------------------------
    post {
        success {
            echo "✅ SUCCESS: Voltik pipeline completed successfully for [${targetEnv.toUpperCase()}]!"
            script {
                def isDeployBranch = (env.CHANGE_ID == null && (env.BRANCH_NAME == 'staging' || env.BRANCH_NAME == 'main'))
                def isTargetPR = (env.CHANGE_ID != null && (env.CHANGE_TARGET == 'staging' || env.CHANGE_TARGET == 'main'))
                if (isDeployBranch || isTargetPR) {
                    def targetChannel = '#deployments'
                    def notifyEnv = isTargetPR ? (env.CHANGE_TARGET == 'main' ? 'production' : 'staging') : targetEnv
                    def liveUrl = (notifyEnv == 'production') ? 'https://voltik-cgm.duckdns.org/' : 'https://voltik-cgm-staging.duckdns.org/'
                    // A PR that touched no tested module ran no checks: say so instead of "passed".
                    def ranChecks = (changedDb && (config?.modules?.database?.enabled ?: false)) ||
                                    (changedApi && (config?.modules?.backend_api?.enabled ?: false)) ||
                                    (changedWeb && (config?.modules?.web?.enabled ?: false)) ||
                                    (changedML && (config?.modules?.ml_service?.enabled ?: false))
                    def header = isDeployBranch
                        ? ((notifyEnv == 'production') ? '🎉 *PRODUCTION DEPLOYED:*' : '🚀 *STAGING DEPLOYED:*')
                        : (ranChecks ? "✅ *PR #${env.CHANGE_ID} CHECKS PASSED:*" : "ℹ️ *PR #${env.CHANGE_ID}: NO MODULE CHANGED, NO CHECKS RAN:*")
                    def notifyScript = "${env.INFRA_DIR}/Jenkins/scripts/notify-slack.sh"
                    def sentViaCard = false

                    if (fileExists(notifyScript)) {
                        try {
                            def durationStr = (currentBuild.durationString ?: 'N/A').replace(' and counting', '').trim()
                            def commitSubject = sh(script: "git log -1 --pretty=format:'%s' 2>/dev/null || echo ''", returnStdout: true).trim()
                            def triggerMode = env.CHANGE_ID ? "Pull Request #${env.CHANGE_ID}" : (isFullBuild ? 'Full Release Build' : 'Incremental CI/CD')

                            def dbEnabled = config?.modules?.database?.enabled ?: false
                            def apiEnabled = config?.modules?.backend_api?.enabled ?: false
                            def webEnabled = config?.modules?.web?.enabled ?: false
                            def mlEnabled = config?.modules?.ml_service?.enabled ?: false

                            def dbState = !dbEnabled ? 'disabled' : (changedDb ? (isDeployBranch ? 'deployed' : 'passed') : 'skipped')
                            def apiState = !apiEnabled ? 'disabled' : (changedApi ? (isDeployBranch ? 'healthy' : 'passed') : 'skipped')
                            def webState = !webEnabled ? 'disabled' : (changedWeb ? (isDeployBranch ? 'deployed' : 'passed') : 'skipped')
                            def mlState = !mlEnabled ? 'disabled' : (changedML ? (isDeployBranch ? 'deployed' : 'passed') : 'skipped')
                            def modulesStatus = "db:${dbState},api:${apiState},web:${webState},ml:${mlState}"
                            def summaryMsg = isDeployBranch
                                ? "Voltik ${notifyEnv} updated and verified healthy."
                                : (ranChecks
                                    ? "All CI checks passed for PR #${env.CHANGE_ID} targeting ${env.CHANGE_TARGET}."
                                    : "No module changed in PR #${env.CHANGE_ID} targeting ${env.CHANGE_TARGET}: no checks ran.")
                            // INFO, not SUCCESS, so the card doesn't say "CI Checks Passed".
                            def notifyStatus = (isDeployBranch || ranChecks) ? 'SUCCESS' : 'INFO'

                            withCredentials([string(credentialsId: 'slack-token', variable: 'SLACK_AUTH')]) {
                                withEnv([
                                    "NOTIFY_SCRIPT=${notifyScript}",
                                    "TARGET_ENV=${notifyEnv}",
                                    "SLACK_CHANNEL=${targetChannel}",
                                    "PIPELINE_STAGE=${currentStage}",
                                    "PIPELINE_MODULES=${modulesStatus}",
                                    "PIPELINE_TRIGGER=${triggerMode}",
                                    "PIPELINE_IS_DEPLOY=${isDeployBranch}",
                                    "PIPELINE_COMMIT_SUBJECT=${commitSubject}",
                                    "PIPELINE_MSG=${summaryMsg}",
                                    "PIPELINE_DURATION=${durationStr}",
                                    "NOTIFY_STATUS=${notifyStatus}"
                                ]) {
                                    sh 'bash "$NOTIFY_SCRIPT" "$NOTIFY_STATUS" "$TARGET_ENV" all "$PIPELINE_MSG" "" "$PIPELINE_DURATION"'
                                }
                            }
                            sentViaCard = true
                        } catch (Exception e) {
                            echo "⚠️ notify-slack.sh failed, falling back to slackSend: ${e.message}"
                        }
                    }

                    if (!sentViaCard) {
                        try {
                            def fallbackMsg = isDeployBranch
                                ? "${header} Voltik ${notifyEnv.capitalize()} updated successfully!\n• *Branch:* `${env.BRANCH_NAME}`\n• *Live URL:* ${liveUrl}"
                                : "${header} Target: `${env.CHANGE_TARGET}` (${env.BRANCH_NAME})"
                            slackSend(
                                channel: targetChannel,
                                color: (isDeployBranch || ranChecks) ? 'good' : '#3182CE',
                                message: fallbackMsg
                            )
                        } catch (Exception ex) {
                            echo "⚠️ Fallback notification error: ${ex.message}"
                        }
                    }
                } else {
                    echo "ℹ️ Branch [${env.BRANCH_NAME}] is not staging/main or a PR targeting them. Silent success (no Slack notification sent)."
                }
            }
            cleanWs()
        }
        failure {
            echo "❌ FAILURE: Pipeline failed at stage: ${currentStage}!"
            script {
                def isDeployBranch = (env.CHANGE_ID == null && (env.BRANCH_NAME == 'staging' || env.BRANCH_NAME == 'main'))
                def isTargetPR = (env.CHANGE_ID != null && (env.CHANGE_TARGET == 'staging' || env.CHANGE_TARGET == 'main'))
                if (isDeployBranch || isTargetPR) {
                    def targetChannel = '#deployments'
                    def notifyEnv = isTargetPR ? (env.CHANGE_TARGET == 'main' ? 'production' : 'staging') : targetEnv
                    def errorHeader = isDeployBranch ? "🚨 *DEPLOYMENT FAILED [${notifyEnv.toUpperCase()}]:*" : "❌ *PR #${env.CHANGE_ID} TESTS FAILED:*"
                    def notifyScript = "${env.INFRA_DIR}/Jenkins/scripts/notify-slack.sh"
                    def sentViaCard = false

                    if (fileExists(notifyScript)) {
                        try {
                            def durationStr = (currentBuild.durationString ?: 'N/A').replace(' and counting', '').trim()
                            def commitSubject = sh(script: "git log -1 --pretty=format:'%s' 2>/dev/null || echo ''", returnStdout: true).trim()
                            def triggerMode = env.CHANGE_ID ? "Pull Request #${env.CHANGE_ID}" : (isFullBuild ? 'Full Release Build' : 'Incremental CI/CD')

                            def dbEnabled = config?.modules?.database?.enabled ?: false
                            def apiEnabled = config?.modules?.backend_api?.enabled ?: false
                            def webEnabled = config?.modules?.web?.enabled ?: false
                            def mlEnabled = config?.modules?.ml_service?.enabled ?: false

                            def dbState = !dbEnabled ? 'disabled' : (currentStage == 'Test: Database' ? 'failed' : (changedDb ? 'passed' : 'skipped'))
                            def apiState = !apiEnabled ? 'disabled' : (currentStage == 'Test: Backend Go API' ? 'failed' : (changedApi ? 'passed' : 'skipped'))
                            def webState = !webEnabled ? 'disabled' : (currentStage == 'Test: Web Portal' ? 'failed' : (changedWeb ? 'passed' : 'skipped'))
                            def mlState = !mlEnabled ? 'disabled' : (currentStage == 'Test: ML Service' ? 'failed' : (changedML ? 'passed' : 'skipped'))
                            def modulesStatus = "db:${dbState},api:${apiState},web:${webState},ml:${mlState}"

                            withCredentials([string(credentialsId: 'slack-token', variable: 'SLACK_AUTH')]) {
                                withEnv([
                                    "NOTIFY_SCRIPT=${notifyScript}",
                                    "TARGET_ENV=${notifyEnv}",
                                    "SLACK_CHANNEL=${targetChannel}",
                                    "PIPELINE_STAGE=${currentStage}",
                                    "PIPELINE_MODULES=${modulesStatus}",
                                    "PIPELINE_TRIGGER=${triggerMode}",
                                    "PIPELINE_IS_DEPLOY=${isDeployBranch}",
                                    "PIPELINE_COMMIT_SUBJECT=${commitSubject}",
                                    "PIPELINE_MSG=Pipeline failed at stage: ${currentStage}",
                                    "PIPELINE_DURATION=${durationStr}"
                                ]) {
                                    sh 'bash "$NOTIFY_SCRIPT" FAILURE "$TARGET_ENV" all "$PIPELINE_MSG" "" "$PIPELINE_DURATION"'
                                }
                            }
                            sentViaCard = true
                        } catch (Exception e) {
                            echo "⚠️ notify-slack.sh failed, falling back to slackSend: ${e.message}"
                        }
                    }

                    if (!sentViaCard) {
                        try {
                            slackSend(
                                channel: targetChannel,
                                color: 'danger',
                                message: "${errorHeader} Pipeline failed at stage: *${currentStage}*!\n• *Branch:* `${env.BRANCH_NAME}`"
                            )
                        } catch (Exception ex) {
                            echo "⚠️ Fallback notification error: ${ex.message}"
                        }
                    }
                } else {
                    echo "ℹ️ Branch [${env.BRANCH_NAME}] is not staging/main or a PR targeting them. Silent failure (no Slack notification sent)."
                }
            }
            cleanWs()
        }
    }
}
