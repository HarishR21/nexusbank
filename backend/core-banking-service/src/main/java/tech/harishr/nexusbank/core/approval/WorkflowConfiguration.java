package tech.harishr.nexusbank.core.approval;

import javax.sql.DataSource;

import org.flowable.engine.ProcessEngine;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@Profile("employee")
class WorkflowConfiguration {
	@Bean(destroyMethod="close")
	@DependsOnDatabaseInitialization
	ProcessEngine approvalEngine(DataSource source, PlatformTransactionManager transactions) {
		var config = new SpringProcessEngineConfiguration();
		config.setDataSource(source);
		config.setTransactionManager(transactions);
		config.setDatabaseSchema("flowable");
		config.setDatabaseSchemaUpdate("false");
		config.setDisableIdmEngine(true);
		config.setDisableEventRegistry(true);
		config.setAsyncExecutorActivate(false);
		var engine = config.buildProcessEngine();
		engine.getRepositoryService().createDeployment().name("Staff approvals").enableDuplicateFiltering()
				.addClasspathResource("review.bpmn20.xml").addClasspathResource("transfer.bpmn20.xml").deploy();
		return engine;
	}
}
