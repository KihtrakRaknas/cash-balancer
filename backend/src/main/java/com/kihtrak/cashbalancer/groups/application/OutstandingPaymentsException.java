package com.kihtrak.cashbalancer.groups.application;

/** A participant cannot leave the group while they owe or are owed a payment. */
public final class OutstandingPaymentsException extends RuntimeException {}
