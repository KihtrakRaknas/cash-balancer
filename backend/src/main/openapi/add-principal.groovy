import com.fasterxml.jackson.dataformat.yaml.YAMLMapper

// Only the backend's build copy needs Spring-specific controller arguments.
def yaml = new YAMLMapper()
def spec = yaml.readValue(new File(project.basedir, '../api-spec/openapi.yaml'), Map)
def principal = '@org.springframework.security.core.annotation.AuthenticationPrincipal ' +
        'com.kihtrak.cashbalancer.users.application.AccountPrincipal principal'

spec.paths.values().each { path ->
    path.values().findAll { it instanceof Map && it.operationId }.each { operation ->
        def security = operation.getOrDefault('security', spec.security)
        if (security && security.every { it.containsKey('bearerAuth') }) {
            operation['x-spring-provide-args'] = [principal]
        }
    }
}

def output = new File(project.build.directory, 'spring-openapi.yaml')
output.parentFile.mkdirs()
yaml.writeValue(output, spec)
