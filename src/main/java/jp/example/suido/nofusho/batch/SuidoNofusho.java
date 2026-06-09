package jp.example.suido.nofusho.batch;

import java.util.ArrayList;
import java.util.List;

/**
 * 上下水道納付書印刷バッチ処理クラス。
 * 上下水道（上水・下水・上下水）の納付書を印刷する。
 */
public class SuidoNofusho {

    // eLマーク印字可否
    private static final int ELMARKINJI_ARI = 1;
    // フォーム設定インデックス定数
    private static final int cJOSUI_      = 0;
    private static final int cJOSUIQREL_  = 1;
    private static final int cGESUI_      = 2;
    private static final int cGESUIQREL_  = 3;
    private static final int cJOGESUI_    = 4;
    private static final int cJOGESUIQREL_ = 5;

    /** フォーム設定リスト */
    private static final FormConfig[] FORM_CONFIG = {
        new FormConfig("ESR01030", ConfigId.fileId_ESF01030),   // cJOSUI_
        new FormConfig("ESR01030", ConfigId.fileId_ESF01030),   // cJOSUIQREL_ (EL/QR版)
        new FormConfig("ESR01032", ConfigId.fileId_ESF01032),   // cGESUI_
        new FormConfig("ESR01032", ConfigId.fileId_ESF01032),   // cGESUIQREL_ (EL/QR版)
        new FormConfig("ESR01034", ConfigId.fileId_ESF01034),   // cJOGESUI_
        new FormConfig("ESR01034", ConfigId.fileId_ESF01034),   // cJOGESUIQREL_ (EL/QR版)
    };

    /** 一覧フォーム設定リスト */
    private static final FormConfig[] FORM_CONFIG_LIST = {
        new FormConfig("ESR01031", ConfigId.fileId_ESF01031),   // 上水一覧
        new FormConfig("ESR01033", ConfigId.fileId_ESF01033),   // 下水一覧
        new FormConfig("ESR01035", ConfigId.fileId_ESF01035),   // 上下水一覧
    };

    private boolean qrLayoutFlg_ = false;
    private int     elmarkprint_  = 0;

    /**
     * 主処理エントリポイント。
     *
     * @param key      印刷パラメータキー
     * @param writer   納付書帳票ライター
     * @param lwriter  一覧帳票ライター
     * @param fwriter  ファイルライター
     */
    public void printReport(BatchPrintKeyEx key,
                            BatchFormWriter writer,
                            BatchFormWriter lwriter,
                            BatchFormWriter fwriter) {

        // ELマーク印字設定の取得
        elmarkprint_ = MakieyaSQL.getCount("GetElmarkPrint",
                new MakieyaSQL.MakieyaArgument().add("batchno", key.getBatchno()),
                int.class);

        // QRレイアウトフラグの設定（業務条件ベース）
        qrLayoutFlg_ = getLayout(key);

        // フォーム情報を設定
        FormConfig targetForm     = getFormConfig(key.getNofushoshu());
        FormConfig targetFormList = getFormConfigList(key.getNofushoshu());
        FileConfig targetFileList = getFileConfigList(key.getNofushoshu());

        // 発送リスト作成
        List<NofushoDTO> hassoList = createHassoList(
                key.getKamokucd(), key.getKibetucd(), key.getKisanYmd(),
                key.getNofushoshu(), key.getShorikbn());

        // 科目別集計リスト作成
        List<SofuDTO> sofuList = createSofuList(key);

        // 納付書印刷
        printNofusho(key, hassoList, writer, lwriter, fwriter,
                targetForm, targetFormList, targetFileList,
                targetForm.getReportId(),
                targetFormList.getReportId(),
                targetFileList.getFileId());

        // 送付リスト出力
        printSofuList(sofuList, lwriter, targetFormList);
    }

    /**
     * QRレイアウト使用フラグを業務条件から判定する。
     *
     * @param key 印刷パラメータキー
     * @return QRレイアウトを使用する場合 true
     */
    private boolean getLayout(BatchPrintKeyEx key) {
        NofushoSpec spec = MakieyaSQL.selectOne("GetNofushoSpec",
                new MakieyaSQL.MakieyaArgument()
                        .add("kamokucd", key.getKamokucd())
                        .add("shorikbn", key.getShorikbn()),
                NofushoSpec.class);

        boolean nofushoshuFlg = isQrTargetNofushoshu(key.getNofushoshu());
        boolean shorikbnFlg   = isQrTargetShorikbn(key.getShorikbn());

        return spec != null && nofushoshuFlg && shorikbnFlg;
    }

    /**
     * 納付書種に応じたフォーム設定を返す。
     *
     * @param nofushoshu 納付書種
     * @return フォーム設定
     */
    private FormConfig getFormConfig(int nofushoshu) {
        FormConfig targetForm;
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
            case JOSUICVSNOFUSHO:
                // eLマーク・eL-QR文言を印字する場合
                if (qrLayoutFlg_ && elmarkprint_ == ELMARKINJI_ARI) {
                    targetForm = FORM_CONFIG[cJOSUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cJOSUI_];
                }
                break;
            case GESUINOFUSHO:
            case GESUICVSNOFUSHO:
                if (qrLayoutFlg_ && elmarkprint_ == ELMARKINJI_ARI) {
                    targetForm = FORM_CONFIG[cGESUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cGESUI_];
                }
                break;
            case JOGESUINOFUSHO:
            case JOGESUICVSNOFUSHO:
                if (qrLayoutFlg_ && elmarkprint_ == ELMARKINJI_ARI) {
                    targetForm = FORM_CONFIG[cJOGESUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cJOGESUI_];
                }
                break;
            default:
                targetForm = FORM_CONFIG[cJOSUI_];
                break;
        }
        return targetForm;
    }

    /**
     * 納付書種に応じた一覧フォーム設定を返す。
     *
     * @param nofushoshu 納付書種
     * @return 一覧フォーム設定
     */
    private FormConfig getFormConfigList(int nofushoshu) {
        FormConfig targetFormList;
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
            case JOSUICVSNOFUSHO:
                targetFormList = FORM_CONFIG_LIST[0];
                break;
            case GESUINOFUSHO:
            case GESUICVSNOFUSHO:
                targetFormList = FORM_CONFIG_LIST[1];
                break;
            case JOGESUINOFUSHO:
            case JOGESUICVSNOFUSHO:
                targetFormList = FORM_CONFIG_LIST[2];
                break;
            default:
                targetFormList = FORM_CONFIG_LIST[0];
                break;
        }
        return targetFormList;
    }

    /**
     * 納付書種に応じたファイル設定を返す。
     *
     * @param nofushoshu 納付書種
     * @return ファイル設定
     */
    private FileConfig getFileConfigList(int nofushoshu) {
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
            case JOSUICVSNOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF01031, "ESF01031");
            case GESUINOFUSHO:
            case GESUICVSNOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF01033, "ESF01033");
            case JOGESUINOFUSHO:
            case JOGESUICVSNOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF01035, "ESF01035");
            default:
                return new FileConfig(ConfigId.fileId_ESF01031, "ESF01031");
        }
    }

    /**
     * 発送リストを作成する。
     *
     * @param kamokuCd   科目コード
     * @param kibetuCd   期別コード
     * @param kisanYmd   起算年月日
     * @param nofushoshu 納付書種
     * @param shorikbn   処理区分
     * @return 発送リスト
     */
    private List<NofushoDTO> createHassoList(int kamokuCd, int kibetuCd,
            String kisanYmd, int nofushoshu, int shorikbn) {
        MakieyaSQL.MakieyaArgument arg = new MakieyaSQL.MakieyaArgument()
                .add("kamokucd",  kamokuCd)
                .add("kibetucd",  kibetuCd)
                .add("kisanYmd",  kisanYmd)
                .add("nofushoshu", nofushoshu)
                .add("shorikbn",  shorikbn);
        return MakieyaSQL.selectList("GetSuidoNofushoHassoList", arg, NofushoDTO.class);
    }

    /**
     * 科目別送付リストを作成する。
     *
     * @param key 印刷パラメータキー
     * @return 送付リスト
     */
    private List<SofuDTO> createSofuList(BatchPrintKeyEx key) {
        MakieyaSQL.MakieyaArgument arg = new MakieyaSQL.MakieyaArgument()
                .add("kamokucd",  key.getKamokucd())
                .add("nofushoshu", key.getNofushoshu());
        return MakieyaSQL.selectList("GetSuidoNofushoSofuList", arg, SofuDTO.class);
    }

    /**
     * 納付書を印刷する。
     *
     * @param key            印刷パラメータキー
     * @param dataList       印刷データリスト
     * @param writer         納付書帳票ライター
     * @param lwriter        一覧帳票ライター
     * @param fwriter        ファイルライター
     * @param targetForm     帳票フォーム設定
     * @param targetFormList 一覧帳票フォーム設定
     * @param targetFileList ファイル設定
     * @param reportName     スプール名（納付書）
     * @param lReportName    スプール名（一覧）
     * @param fReportName    スプール名（ファイル）
     */
    private void printNofusho(BatchPrintKeyEx key,
                              List<NofushoDTO> dataList,
                              BatchFormWriter writer,
                              BatchFormWriter lwriter,
                              BatchFormWriter fwriter,
                              FormConfig targetForm,
                              FormConfig targetFormList,
                              FileConfig targetFileList,
                              String reportName,
                              String lReportName,
                              String fReportName) {

        int count      = 0;
        int printPage  = 1;
        String skbtid  = "";

        for (NofushoDTO dto : dataList) {
            count++;

            // 帳票整理番号の取得
            String chohyoSeiriNo = ChohyoSeiriNoManager.getInstance()
                    .insert(targetForm.getReportId(), dto.getPersonno());

            // 標準納付書DTOの編集
            StdNofushoFormDTOEx nofu = BatchNofushoUtils.editStdNofusho(
                    dto, EnumNofuShoriKbn.NOMAL.getValue(),
                    targetForm.getReportId(), reportName, printPage,
                    count, skbtid, chohyoSeiriNo);

            // eLマーク印字（1枚2頁印字のため Map 印字）
            if (count % 2 == 0) {
                writer.printField("ImgeLMark1", nofu.getImgelmark());
            } else {
                writer.printField("ImgeLMark", nofu.getImgelmark());
                writer.printField("ImgeLMark1", null);
            }

            // 水道納付書対応
            if (key.getNofushoshu() >= EnumNofushoShuEx.JOSUINOFUSHO.getValue()
                    && key.getNofushoshu() <= EnumNofushoShuEx.JOGESUICVSNOFUSHO.getValue()) {

                BatchNofushoUtilsEx batchUtilEx = new BatchNofushoUtilsEx();
                SuidoCvsNofushoFormDTO suidonofu = batchUtilEx.getSuidoNofusho(dto);
                writer.print(suidonofu);
            }

            // 納付書の出力
            writer.printLine(nofu);

            printPage++;
        }
    }

    /**
     * 送付リストを印刷する。
     *
     * @param sofuList       送付リスト
     * @param lwriter        一覧帳票ライター
     * @param targetFormList 一覧帳票フォーム設定
     */
    private void printSofuList(List<SofuDTO> sofuList,
                               BatchFormWriter lwriter,
                               FormConfig targetFormList) {
        for (SofuDTO sofu : sofuList) {
            SofuFormDTO sofuDto = BatchNofushoUtils.editSofu(sofu, targetFormList.getReportId());
            lwriter.printLine(sofuDto);
        }
    }

    // ----------------------------------------------------------------
    // ユーティリティメソッド
    // ----------------------------------------------------------------

    private boolean isQrTargetNofushoshu(int nofushoshu) {
        EnumNofushoShuEx e = EnumNofushoShuEx.cast(nofushoshu);
        return e == EnumNofushoShuEx.JOSUINOFUSHO
                || e == EnumNofushoShuEx.GESUINOFUSHO
                || e == EnumNofushoShuEx.JOGESUINOFUSHO
                || e == EnumNofushoShuEx.JOSUICVSNOFUSHO
                || e == EnumNofushoShuEx.GESUICVSNOFUSHO
                || e == EnumNofushoShuEx.JOGESUICVSNOFUSHO;
    }

    private boolean isQrTargetShorikbn(int shorikbn) {
        return shorikbn == EnumShorikbn.HONZEI.getValue()
                || shorikbn == EnumShorikbn.KARITEI.getValue();
    }
}
