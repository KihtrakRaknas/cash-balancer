package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import org.springframework.stereotype.Service;

/** Checks username availability without reserving a name or exposing account details. */
@Service
public final class UsernameService {

	private final UserRepository users;

	public UsernameService(UserRepository users) {
		this.users = users;
	}

	/**
	 * Checks the same case-insensitive namespace used by account creation.
	 *
	 * @param username candidate username
	 * @return true if no account currently owns the name
	 */
	public boolean isAvailable(String username) {
		return users.findByUsername(username).isEmpty();
	}
}
