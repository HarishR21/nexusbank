package tech.harishr.nexusbank.core.verification;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.exceptions.JedisException;

@Component
@Profile("identity & !employee")
class TransactionCodes {
	private static final String ISSUE = """
			local now = tonumber(redis.call('TIME')[1])
			redis.call('ZREMRANGEBYSCORE',KEYS[1],'-inf',now-300)
			if redis.call('ZCARD',KEYS[1]) >= 3 or redis.call('EXISTS',KEYS[2]) == 1 then return 0 end
			redis.call('ZADD',KEYS[1],now,ARGV[1])
			redis.call('EXPIRE',KEYS[1],300)
			redis.call('SET',KEYS[2],1,'EX',30)
			redis.call('SET',KEYS[3],ARGV[2],'EX',180)
			return 1
			""";
	private final SecureRandom random = new SecureRandom();
	private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
	private final String host;
	private final int port;
	private final JavaMailSender mail;

	TransactionCodes(@Value("${REDIS_HOST:127.0.0.1}") String host, @Value("${REDIS_PORT:6379}") int port,
			JavaMailSender mail) {
		this.host = host;
		this.port = port;
		this.mail = mail;
	}

	private String key(UUID id) {
		return "payment:code:" + id;
	}

	void send(ChallengeStore.Challenge challenge, String email, UUID previous) {
		var payment = challenge.instruction();
		String prefix = "payment:owner:" + payment.customer();
		try (var redis = new Jedis(host, port)) {
			String old = previous == null ? null : redis.get(key(previous));
			String code;
			do {
				code = String.format(Locale.ROOT, "%06d", random.nextInt(1000000));
			} while (old != null && encoder.matches(previous.toString() + code, old));
			var issued = redis.eval(ISSUE, List.of(prefix + ":sends", prefix + ":wait", key(challenge.id())),
					List.of(challenge.id().toString(), encoder.encode(challenge.id().toString() + code)));
			if (!Long.valueOf(1).equals(issued)) {
				throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
			}
			var message = new SimpleMailMessage();
			message.setFrom("payments@nexusbank.invalid");
			message.setTo(email);
			message.setSubject("NexusBank payment verification");
			String purpose = payment.amount() == null ? "register a beneficiary" : "transfer INR " + payment.amount();
			message.setText("Code " + code + " to " + purpose + " to " + payment.maskedDestination()
					+ ". Valid for three minutes. Never share this code.");
			mail.send(message);
			if (previous != null) {
				redis.del(key(previous));
			}
		} catch (MailException | JedisException failure) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
		}
	}

	// Caller holds the PostgreSQL instruction and challenge locks for this entire check.
	boolean matches(ChallengeStore.Challenge challenge, String code) {
		try (var redis = new Jedis(host, port)) {
			String key = key(challenge.id());
			String digest = redis.get(key);
			if (digest == null) {
				throw new ResponseStatusException(HttpStatus.GONE);
			}
			boolean accepted = encoder.matches(challenge.id().toString() + code, digest);
			if ((accepted || challenge.attempts() == 4) && redis.del(key) != 1) {
				throw new ResponseStatusException(HttpStatus.GONE);
			}
			return accepted;
		} catch (JedisException failure) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
		}
	}
}
