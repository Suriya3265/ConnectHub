package com.connecthub.conversation;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class GroupConversationSchemaMigration implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public GroupConversationSchemaMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureLeadingColumnIndex("user_one_id", "idx_conversations_user_one");
        ensureLeadingColumnIndex("user_two_id", "idx_conversations_user_two");
        Integer legacyIndex = jdbc.queryForObject("""
                select count(*) from information_schema.statistics
                where table_schema = database() and table_name = 'conversations'
                  and index_name = 'uk_conversations_direct_pair'
                """, Integer.class);
        if (legacyIndex != null && legacyIndex > 0) {
            jdbc.execute("alter table conversations drop index uk_conversations_direct_pair");
        }
        jdbc.update("""
                insert ignore into conversation_members (conversation_id, user_id)
                select id, user_one_id from conversations
                """);
        jdbc.update("""
                insert ignore into conversation_members (conversation_id, user_id)
                select id, user_two_id from conversations
                """);
    }

    private void ensureLeadingColumnIndex(String columnName, String indexName) {
        Integer indexCount = jdbc.queryForObject("""
                select count(*) from information_schema.statistics
                where table_schema = database() and table_name = 'conversations'
                  and column_name = ? and seq_in_index = 1
                  and index_name <> 'uk_conversations_direct_pair'
                """, Integer.class, columnName);
        if (indexCount == null || indexCount == 0) {
            jdbc.execute("alter table conversations add index " + indexName + " (" + columnName + ")");
        }
    }
}
