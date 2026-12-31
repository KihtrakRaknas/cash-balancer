import com.fasterxml.jackson.dataformat.yaml.YAMLMapper

// Only the backend's build copy needs Spring-specific controller arguments.
def yaml = new YAMLMapper()
def spec = yaml.readValue(new File(project.basedir, '../api-spec/openapi.yaml'), Map)
def principal = '@org.springframework.security.core.annotation.AuthenticationPrincipal ' +
        'com.kihtrak.cashbalancer.shared.application.AccountPrincipal principal'

def requiredUserId = '@com.kihtrak.cashbalancer.shared.adapter.in.http.RequiredUserId java.util.UUID userId'

spec.paths.values().each { path ->
    path.values().findAll { it instanceof Map && it.operationId }.each { operation ->
        def security = operation.getOrDefault('security', spec.security)
        if (security && security.every { it.containsKey('bearerAuth') }) {
            operation['x-spring-provide-args'] = [operation.operationId == 'registerUser' ? principal : requiredUserId]
        }
    }
}

def output = new File(project.build.directory, 'spring-openapi.yaml')
output.parentFile.mkdirs()
yaml.writeValue(output, spec)
