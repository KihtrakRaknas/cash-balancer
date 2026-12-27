package component;

import org.springframework.test.context.ActiveProfilesResolver;

/** Restricts component tests to memory or credential-free emulators. */
final class ComponentTestProfiles implements ActiveProfilesResolver {

	@Override
	public String[] resolve(Class<?> testClass) {
		return switch (System.getProperty("component.store", "memory")) {
			case "memory" -> new String[]{"local"};
			case "emulator" -> new String[]{"component-emulator"};
			default -> throw new IllegalArgumentException("component.store must be memory or emulator");
		};
	}
}
