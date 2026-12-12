pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
    }

    triggers {
        pollSCM('H/5 * * * *')
    }

    stages {
        stage('Build API image and run backend tests') {
            steps {
                sh 'docker build --tag chemist-shop-api:ci-${BUILD_NUMBER} .'
            }
        }

        stage('Build web image and run frontend checks') {
            steps {
                sh 'docker build --tag chemist-shop-web:ci-${BUILD_NUMBER} ./frontend'
            }
        }
    }
}