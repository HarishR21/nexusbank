package tech.harishr.nexusbank.core.organization;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
@Profile("employee")
class DirectoryRedis {
	@Bean
	LettuceConnectionFactory directoryConnection(@Value("${REDIS_HOST:127.0.0.1}") String host,
			@Value("${REDIS_PORT:6379}") int port) {
		var client = LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(500)).build();
		return new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port), client);
	}

	@Bean
	StringRedisTemplate directoryCache(LettuceConnectionFactory directoryConnection) {
		return new StringRedisTemplate(directoryConnection);
	}
}
