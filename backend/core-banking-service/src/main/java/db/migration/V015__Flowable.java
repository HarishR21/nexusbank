package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

// Pinned to Flowable 8.0.0. Preserve these scripts before upgrading the dependency.
public class V015__Flowable extends BaseJavaMigration {
	@Override
	public void migrate(Context context) throws Exception {
		var connection = context.getConnection();
		try (var sql = connection.createStatement()) {
			sql.execute("CREATE SCHEMA flowable");
			sql.execute("SET LOCAL search_path TO flowable");
			for (String script : new String[]{"common/db/create/flowable.postgres.create.common.sql",
					"db/create/flowable.postgres.create.engine.sql", "db/create/flowable.postgres.create.history.sql"}) {
				ScriptUtils.executeSqlScript(connection, new ClassPathResource("org/flowable/" + script));
			}
			sql.execute("GRANT USAGE ON SCHEMA flowable TO core_user");
			sql.execute("GRANT SELECT,INSERT,UPDATE,DELETE ON ALL TABLES IN SCHEMA flowable TO core_user");
			sql.execute("SET LOCAL search_path TO migration");
		}
	}
}
