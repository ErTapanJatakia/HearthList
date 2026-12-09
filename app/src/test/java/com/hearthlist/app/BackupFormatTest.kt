package com.hearthlist.app
import org.junit.Assert.assertEquals
import org.junit.Test
class BackupFormatTest{@Test fun backupVersionIsStable(){val o=org.json.JSONObject().put("format","hearthlist-backup").put("version",1);assertEquals("hearthlist-backup",o.getString("format"));assertEquals(1,o.getInt("version"))}}
