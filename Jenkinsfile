pipeline {
    agent any
    environment {
        IMAGE_NAME = 'asar9916/springboot-k8s-demo'
        K8S_NAMESPACE = 'demo'
        KUBECONFIG = '/var/lib/jenkins/.kube/config'
    }
    stages {
        stage('Checkout') {
            steps { checkout scm }
        }
        stage('Build and Test') {
            steps {
                sh 'java -version'
                sh 'mvn -B clean verify'
            }
        }
        stage('Build Docker Image') {
            steps {
                sh 'docker build -t $IMAGE_NAME:$BUILD_NUMBER -t $IMAGE_NAME:latest .'
            }
        }
        stage('Push to Docker Hub') {
            steps {
                withCredentials([usernamePassword(credentialsId: 'dockerhub-creds',
                    usernameVariable: 'DOCKER_USER', passwordVariable: 'DOCKER_PASS')]) {
                    sh '''
                      echo "$DOCKER_PASS" | docker login -u "$DOCKER_USER" --password-stdin
                      docker push "$IMAGE_NAME:$BUILD_NUMBER"
                      docker push "$IMAGE_NAME:latest"
                      docker logout
                    '''
                }
            }
        }
        stage('Deploy to Kubernetes') {
            steps {
                sh '''
                  sed "s|DOCKERHUB_USERNAME|$DOCKER_USER_NAME|g; s|IMAGE_TAG|$BUILD_NUMBER|g" k8s/deployment.yaml > /tmp/demo-deployment.yaml
                  kubectl apply -f k8s/namespace.yaml
                  kubectl apply -f /tmp/demo-deployment.yaml
                  kubectl apply -f k8s/service.yaml
                  kubectl rollout status deployment/springboot-app -n demo --timeout=180s
                '''
            }
        }
    }
    post {
        always { sh 'docker image prune -f || true' }
        success { echo 'Build, image push and Kubernetes deployment completed.' }
        failure { echo 'Pipeline failed. Review the stage logs.' }
    }
}
